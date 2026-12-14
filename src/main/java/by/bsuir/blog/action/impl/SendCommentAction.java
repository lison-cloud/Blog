package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.security.CommentVisibility;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.ServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * Stores a comment by the logged-in user and goes back to the post (post/redirect/get, so reloading
 * the page does not send it again). An empty comment shows the post again with a message and what
 * was typed; a post that does not exist, and a draft the user may not see, is 404. A member's
 * comment that waits for an admin's approval (decision 11) is announced with a notice.
 */
public class SendCommentAction
        implements Action {

    private final PostCommentService postCommentService;
    private final PostService postService;

    public SendCommentAction(PostCommentService postCommentService, PostService postService) {
        this.postCommentService = postCommentService;
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        SessionUser user = SessionUser.current(request);

        String postSlug = (String) request.getParameter(SLUG_PARAM);
        String commentContent = (String) request.getParameter(COMMENT_CONTENT);

        try {
            Optional<Post> post = this.postService.getBySlug(postSlug);
            // a draft the user may not see is 404, as on its page
            if (!post.isPresent() || !PostVisibility.isVisible(post.get(), Optional.of(user))) {
                return Action.notFound(response);
            }

            PostComment postComment = new PostComment();
            postComment.setText(commentContent);
            postComment.setUserId(user.getId());
            boolean waiting;
            try {
                // writers' and admins' comments are never held (the role is the stored one: AccountCheck)
                waiting = this.postCommentService.save(postComment, post.get().getId(), user.isWriter());
            } catch (ValidationException e) {
                return this.showPostWithFailure(request, CommentVisibility.keepVisible(post.get(), Optional.of(user)),
                        commentContent);
            }
            if (waiting) {
                // the comment is shown to its author, marked as waiting; the notice says why
                Notice.flash(request, Notice.success("blog.comment.waiting.sent"));
            }
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (ServiceException e) {
            throw new ActionException(e);
        }

        return ActionResult.redirect(Routes.post(postSlug));
    }

    private ActionResult showPostWithFailure(HttpServletRequest request, Post post, String commentContent) {
        request.setAttribute("post", post);
        request.setAttribute("comment_failure", true);
        request.setAttribute("failure_message", "blog.commentinvalid");
        request.setAttribute("commentText", commentContent);
        return ActionResult.forward("/WEB-INF/pages/postDetail.jsp");
    }
}
