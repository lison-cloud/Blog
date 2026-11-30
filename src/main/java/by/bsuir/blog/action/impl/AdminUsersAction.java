package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.view.Notice;

/**
 * The admin's list of users, a page at a time (request attributes {@code users} and {@code listPage}),
 * with the notice of the last admin action, if any. A page that does not exist is 404.
 */
public class AdminUsersAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/adminUsers.jsp");

    private final UserService userService;

    public AdminUsersAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        Optional<Page<UserSummary>> page;
        try {
            page = this.userService.getPage(Action.pageParameter(request));
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }
        if (!page.isPresent()) {
            return Action.notFound(response);
        }
        request.setAttribute("users", page.get().getItems());
        request.setAttribute("listPage", page.get());
        Notice.take(request);
        return VIEW;
    }

    /**
     * Where an admin action on a user goes back to: the page of the list it was sent from (the
     * form's {@code page} field, if it is a positive number)
     */
    static ActionResult listPage(HttpServletRequest request) {
        int page = Action.pageParameter(request);
        return ActionResult.redirect("/controller?action=adminUsers" + (page > 1 ? "&page=" + page : ""));
    }
}
