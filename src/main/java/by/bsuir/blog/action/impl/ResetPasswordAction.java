package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.PasswordGenerator;
import by.bsuir.blog.view.Notice;

/**
 * Resets a user's password to a random temporary one (POST by an admin, from the list of users:
 * {@code userId}), the admin's way of helping a user who forgot theirs (plan decision 4). The new
 * password is shown once, on the page this action forwards to, which the browser is told not to
 * store; it is not put into the session, a notice or the log. The user's sessions end at their next
 * request ({@code AccountCheck} sees the new password). An admin's own password is changed on the
 * settings page instead; an unknown user is 404.
 */
public class ResetPasswordAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/adminPassword.jsp");

    private final UserService userService;
    private final PasswordGenerator passwords;

    public ResetPasswordAction(UserService userService, PasswordGenerator passwords) {
        this.userService = userService;
        this.passwords = passwords;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long userId = Action.idParameter(request, USER_ID);
        if (userId == 0) {
            return Action.notFound(response);
        }
        if (userId == SessionUser.current(request).getId()) {
            Notice.flash(request, Notice.failure("blog.admin.ownpassword"));
            return AdminUsersAction.listPage(request);
        }
        String temporary = this.passwords.generate();
        Optional<Account> account;
        try {
            account = this.userService.getAccount(userId);
            if (!account.isPresent()) {
                return Action.notFound(response);
            }
            User user = new User();
            user.setId(userId);
            this.userService.changePassword(user, temporary);
        } catch (ValidationException | UserServiceException e) {
            throw new ActionException(e);
        }
        // a page with a password: neither the browser nor a proxy may keep it
        response.setHeader("Cache-Control", "no-store");
        request.setAttribute("resetLogin", account.get().getLogin());
        request.setAttribute("temporaryPassword", temporary);
        request.setAttribute("backPage", Action.pageParameter(request));
        return VIEW;
    }
}
