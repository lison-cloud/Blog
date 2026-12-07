package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.security.CommentVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Deletes a comment: its author may delete it, and an admin may delete any. Who is asking comes
 * from the session, never from the request, and is compared with the comment's author by id. Goes back to the post the form names (only used to build
 * the address, so a wrong one costs nothing); an unknown comment is 404, someone else's 403.
 */
public class DeleteCommentAction
        implements Action {

    private final PostCommentService postCommentService;

    public DeleteCommentAction(PostCommentService postCommentService) {
        this.postCommentService = postCommentService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        long commentId = Action.idParameter(request, COMMENT_ID);
        if (commentId == 0) {
            return Action.notFound(response);
        }
        try {
            Optional<PostComment> comment = this.postCommentService.getById(commentId);
            // someone else's waiting comment is 404, as on the post, so that it is not revealed
            if (!comment.isPresent() || !CommentVisibility.isVisible(comment.get(), Optional.of(user))) {
                return Action.notFound(response);
            }
            if (!user.mayDelete(comment.get().getUserId())) {
                return Action.forbidden(response);
            }
            this.postCommentService.delete(commentId);
        } catch (ValidationException | PostCommentServiceException e) {
            throw new ActionException(e);
        }
        String postSlug = request.getParameter(SLUG_PARAM);
        if (postSlug == null || postSlug.isEmpty()) {
            return ActionResult.home();
        }
        return ActionResult.redirect(Routes.post(postSlug));
    }

}
