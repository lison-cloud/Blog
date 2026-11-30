package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.ServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Stores a comment by the logged-in user and goes back to the post (post/redirect/get, so reloading
 * the page does not send it again). An empty comment shows the post again with a message and what
 * was typed; a post that does not exist, and a draft the user may not see, is 404.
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
            postComment.setUserLogin(user.getLogin());
            try {
                this.postCommentService.save(postComment, post.get().getId());
            } catch (ValidationException e) {
                return this.showPostWithFailure(request, post.get(), commentContent);
            }
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (ServiceException e) {
            throw new ActionException(e);
        }

        return ActionResult.redirect("/controller?action=postDetail&" + SLUG_PARAM + "=" + PostEditor.encode(postSlug));
    }

    private ActionResult showPostWithFailure(HttpServletRequest request, Post post, String commentContent) {
        request.setAttribute("post", post);
        request.setAttribute("comment_failure", true);
        request.setAttribute("failure_message", "blog.commentinvalid");
        request.setAttribute("commentText", commentContent);
        return ActionResult.forward("/WEB-INF/pages/postDetail.jsp");
    }
}
