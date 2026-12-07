package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Saves the new text of one's own comment (POST from {@link EditCommentAction}'s form) and goes back
 * to the comment on its post (post/redirect/get). The checks are those of the form, on the stored
 * comment: 404 for no comment or a post the user may not see, 403 for someone else's. A blank text
 * shows the form again with a message and what was typed, as for a new comment.
 */
public class UpdateCommentAction
        implements Action {

    private final PostCommentService postCommentService;
    private final PostService postService;

    public UpdateCommentAction(PostCommentService postCommentService, PostService postService) {
        this.postCommentService = postCommentService;
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        Optional<ActionResult> refused = EditCommentAction.load(this.postCommentService, this.postService, request,
                response);
        if (refused.isPresent()) {
            return refused.get();
        }
        PostComment comment = (PostComment) request.getAttribute("comment");
        Post post = (Post) request.getAttribute("post");
        String text = request.getParameter(COMMENT_CONTENT);
        try {
            if (!this.postCommentService.update(comment.getId(), text)) {
                // deleted since it was read
                return Action.notFound(response);
            }
        } catch (ValidationException e) {
            request.setAttribute("comment_failure", true);
            request.setAttribute("failure_message", "blog.commentinvalid");
            request.setAttribute("commentText", text);
            return EditCommentAction.VIEW;
        } catch (PostCommentServiceException e) {
            throw new ActionException(e);
        }
        return ActionResult.redirect("/controller?action=postDetail&" + SLUG_PARAM + "="
                + PostEditor.encode(post.getSlug()) + "#comment-" + comment.getId());
    }
}
