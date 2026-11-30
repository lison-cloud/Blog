package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * The logged-in member's settings page: name and surname, email and login, password. Each part is a
 * form of its own that posts to {@link UpdateProfileAction}, {@link UpdateAccountAction} or
 * {@link ChangePasswordAction}; those redirect back here with a {@link Notice} on success and forward
 * to the page again, with the typed values and a message, on failure.
 */
public class SettingsAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/settings.jsp");

    private final UserService userService;

    public SettingsAction(UserService userService) {
        this.userService = userService;
    }

    /** The address of the settings page, for the redirect after a successful change */
    static final ActionResult PAGE = ActionResult.redirect("/controller?action=settings");

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        Notice.take(request);
        return show(this.userService, request, response);
    }

    /**
     * Sets {@code user}, the stored account of the logged-in member, and returns the settings page;
     * the other settings actions call it to show the page again after a failure
     */
    static ActionResult show(UserService userService, HttpServletRequest request, HttpServletResponse response)
            throws ActionException {
        Optional<User> user;
        try {
            user = userService.getByLogin(SessionUser.current(request).getLogin());
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }
        if (!user.isPresent()) {
            return Action.notFound(response);
        }
        request.setAttribute("user", user.get());
        return VIEW;
    }

    /** Shows the settings page again with the failure of the form {@code form} and its message */
    static ActionResult failure(UserService userService, HttpServletRequest request, HttpServletResponse response,
            String form, String messageKey) throws ActionException {
        request.setAttribute(form + "_failure", true);
        request.setAttribute("failure_message", messageKey);
        return show(userService, request, response);
    }
}
