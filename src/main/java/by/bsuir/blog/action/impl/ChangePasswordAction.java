package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WrongPasswordException;
import by.bsuir.blog.view.Notice;

/**
 * Changes the logged-in member's password (POST, from the settings page): the current password, and
 * the new one twice. The member's other sessions end at their next request ({@code AccountCheck}
 * sees the new password stamp); this one is logged in again with the new stamp, under a new session
 * id and CSRF token.
 */
public class ChangePasswordAction
        implements Action {

    /** The new password; the current one is {@link #PASSWD_PARAM} and the repeat {@link #PASSWD_REPEAT_PARAM} */
    static final String NEW_PASSWD_PARAM = "newPassword";

    private final UserService userService;

    public ChangePasswordAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        String newPasswd = request.getParameter(NEW_PASSWD_PARAM);
        if (newPasswd == null || !newPasswd.equals(request.getParameter(PASSWD_REPEAT_PARAM))) {
            return SettingsAction.failure(this.userService, request, response, "password", "blog.passwordmismatch");
        }
        Optional<Account> account;
        try {
            this.userService.changePassword(user.getId(), request.getParameter(PASSWD_PARAM), newPasswd);
            account = this.userService.getAccount(user.getId());
        } catch (WrongPasswordException e) {
            return SettingsAction.failure(this.userService, request, response, "password", "blog.wrongpassword");
        } catch (ValidationException e) {
            return SettingsAction.failure(this.userService, request, response, "password", "blog.passwordinvalid");
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }
        if (!account.isPresent()) {
            throw new ActionException("the account " + user.getId() + " vanished while its password was changed");
        }
        SessionUser.logIn(request, account.get());
        Notice.flash(request, Notice.success("blog.passwordchanged"));
        return SettingsAction.PAGE;
    }
}
