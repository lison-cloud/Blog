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
 * Approves a comment of the moderation queue (POST by an admin: {@code commentId}, and the queue's
 * {@code page} to go back to): everyone sees it from now on, and its author's later comments appear
 * at once. A comment that no longer waits (approved or deleted meanwhile, by another admin) is said
 * in the notice; a missing or malformed id is 404.
 */
public class ApproveCommentAction
        implements Action {

    private final PostCommentService postCommentService;

    public ApproveCommentAction(PostCommentService postCommentService) {
        this.postCommentService = postCommentService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long commentId = Action.idParameter(request, COMMENT_ID);
        if (commentId == 0) {
            return Action.notFound(response);
        }
        try {
            Optional<PostComment> approved = this.postCommentService.approve(commentId);
            Notice.flash(request, approved.isPresent()
                    ? Notice.success("blog.moderation.approved", approved.get().getUserLogin())
                    : Notice.failure("blog.moderation.gone"));
        } catch (ValidationException | PostCommentServiceException e) {
            throw new ActionException(e);
        }
        return AdminCommentsAction.listPage(request);
    }
}
