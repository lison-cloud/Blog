package by.bsuir.blog.action.impl;

import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.ServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Stores a comment by the logged-in user and goes back to the post (post/redirect/get, so reloading
 * the page does not send it again). An empty comment shows the post again with a message and what
 * was typed; a post that does not exist is 404.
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
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String login = SessionUser.current(request).getLogin();

        String postSlug = (String) request.getParameter(SLUG_PARAM);
        String commentContent = (String) request.getParameter(COMMENT_CONTENT);

        try {
            PostComment postComment = new PostComment();
            postComment.setText(commentContent);
            postComment.setUserLogin(login);

            if (!this.postCommentService.save(postComment, postSlug)) {
                return Action.notFound(response);
            }

        } catch (ValidationException e) {
            return this.showPostWithFailure(request, response, postSlug, commentContent);
        } catch (ServiceException e) {
            throw new ActionException(e);
        }

        return "/blog/controller?action=postDetail&" + SLUG_PARAM + "=" + PostEditor.encode(postSlug);
    }

    private String showPostWithFailure(HttpServletRequest request, HttpServletResponse response, String postSlug,
            String commentContent) throws ActionException {
        Optional<Post> post;
        try {
            post = this.postService.getBySlug(postSlug);
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (ServiceException e) {
            throw new ActionException(e);
        }
        if (!post.isPresent()) {
            return Action.notFound(response);
        }
        request.setAttribute("post", post.get());
        request.setAttribute("comment_failure", true);
        request.setAttribute("failure_message", "blog.commentinvalid");
        request.setAttribute("commentText", commentContent);
        return "/WEB-INF/pages/postDetail.jsp";
    }
}
