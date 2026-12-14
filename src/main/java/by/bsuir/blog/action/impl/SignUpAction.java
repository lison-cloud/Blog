package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public class SignUpAction
        implements Action {

    private final UserService userService;

    public SignUpAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        if (SessionUser.of(request).isPresent()) {
            return ActionResult.home();
        }

        // GET shows the form; only a POST creates an account
        if (!AccessRule.POST.equals(request.getMethod())) {
            return ActionResult.forward("/WEB-INF/pages/signUp.jsp");
        }

        String email = (String) request.getParameter(EMAIL_PARAM);
        String login = (String) request.getParameter(LOGIN_PARAM);
        String passwd = (String) request.getParameter(PASSWD_PARAM);
        // the password is typed twice, so that a typo does not lock the new account out
        if (passwd == null || !passwd.equals(request.getParameter(PASSWD_REPEAT_PARAM))) {
            return this.failure(request, "blog.passwordmismatch");
        }

        User user;
        try {
            user = this.userService.register(email, login, passwd);
        } catch (EmailTakenException e) {
            return this.failure(request, "blog.emailtaken");
        } catch (LoginTakenException e) {
            return this.failure(request, "blog.logintaken");
        } catch (ValidationException e) {
            return this.failure(request, "blog.signupinvalid");
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }

        // the session is logged in only now, after the account exists, and under a new id
        Optional<Account> account;
        try {
            account = this.userService.getAccount(user.getId());
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }
        if (!account.isPresent()) {
            throw new ActionException("the account " + user.getId() + " vanished right after sign-up");
        }
        SessionUser.logIn(request, account.get());
        // a visitor who went from the log-in page to sign up goes back where the log-in would have
        return AccessControl.takeTarget(request.getSession()).map(ActionResult::redirect).orElse(ActionResult.home());
    }

    private ActionResult failure(HttpServletRequest request, String messageKey) {
        request.setAttribute("signup_failure", true);
        request.setAttribute("failure_message", messageKey);
        return ActionResult.forward("/WEB-INF/pages/signUp.jsp");
    }
}
