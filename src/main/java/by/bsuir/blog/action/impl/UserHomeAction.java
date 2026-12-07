package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.UserService;

/** The logged-in member's own page: their profile as {@link UserProfileAction} shows it, drafts counted */
public class UserHomeAction
        implements Action {

    private final UserService userService;
    private final PostService postService;

    public UserHomeAction(UserService userService, PostService postService) {
        this.userService = userService;
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        return UserProfileAction.show(this.userService, this.postService, request, response,
                SessionUser.current(request).getLogin(), "/WEB-INF/pages/userHome.jsp");
    }
}
