package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * Deletes a comment of the moderation queue (POST by an admin: {@code commentId}, and the queue's
 * {@code page} to go back to). Only a waiting comment: one approved meanwhile stays, and the notice
 * says it no longer waits (an admin deletes an approved comment under its post). A missing or
 * malformed id is 404.
 */
public class DeleteWaitingCommentAction
        implements Action {

    private final PostCommentService postCommentService;

    public DeleteWaitingCommentAction(PostCommentService postCommentService) {
        this.postCommentService = postCommentService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long commentId = Action.idParameter(request, COMMENT_ID);
        if (commentId == 0) {
            return Action.notFound(response);
        }
        try {
            Optional<PostComment> deleted = this.postCommentService.deleteWaiting(commentId);
            Notice.flash(request, deleted.isPresent()
                    ? Notice.success("blog.moderation.deleted", deleted.get().getUserLogin())
                    : Notice.failure("blog.moderation.gone"));
        } catch (ValidationException | PostCommentServiceException e) {
            throw new ActionException(e);
        }
        return AdminCommentsAction.listPage(request);
    }
}
