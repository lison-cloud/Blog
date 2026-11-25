package by.bsuir.blog.action.impl;

import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;

public class DefaultAction
        implements Action {

    private final PostService postService;

    public DefaultAction(PostService postService) {
        this.postService = postService;
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        List<Post> posts;
        try {
            posts = this.postService.getLatestPost();
        } catch (PostServiceException e) {
            throw new ActionException("Can't get posts", e);
        }
        request.setAttribute("posts", posts);
        return "/WEB-INF/pages/main.jsp";
    }

}
