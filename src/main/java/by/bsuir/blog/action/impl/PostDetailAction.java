package by.bsuir.blog.action.impl;

import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public class PostDetailAction
        implements Action {

    private final PostService postService;

    public PostDetailAction(PostService postService) {
        this.postService = postService;
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String postSlug = (String) request.getParameter(SLUG_PARAM);

        Optional<Post> post;
        try {
            post = this.postService.getBySlug(postSlug);
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }

        if (!post.isPresent())
            return Action.notFound(response);

        request.setAttribute("post", post.get());
        return "/WEB-INF/pages/postDetail.jsp";
    }

}
