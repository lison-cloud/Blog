package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WrongPasswordException;
import by.bsuir.blog.view.Notice;

/**
 * Changes the logged-in member's email and login, confirmed with their current password (POST, from
 * the settings page). The session's copy of the login is brought up to date by {@code AccountCheck}
 * on the next request, the redirect.
 */
public class UpdateAccountAction
        implements Action {

    private final UserService userService;

    public UpdateAccountAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        try {
            this.userService.changeAccount(SessionUser.current(request).getId(), request.getParameter(PASSWD_PARAM),
                    request.getParameter(EMAIL_PARAM), request.getParameter(LOGIN_PARAM));
        } catch (WrongPasswordException e) {
            return SettingsAction.failure(this.userService, request, response, "account", "blog.wrongpassword");
        } catch (EmailTakenException e) {
            return SettingsAction.failure(this.userService, request, response, "account", "blog.emailtaken");
        } catch (LoginTakenException e) {
            return SettingsAction.failure(this.userService, request, response, "account", "blog.logintaken");
        } catch (ValidationException e) {
            return SettingsAction.failure(this.userService, request, response, "account", "blog.accountinvalid");
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }
        Notice.flash(request, Notice.success("blog.accountsaved"));
        return SettingsAction.PAGE;
    }
}
