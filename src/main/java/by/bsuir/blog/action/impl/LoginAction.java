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
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public class LoginAction
        implements Action {

    private final UserService userService;

    public LoginAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        if (SessionUser.of(request).isPresent()) {
            return ActionResult.home();
        }

        // GET shows the form, and remembers the page the link asks to come back to; only a POST logs in
        if (!AccessRule.POST.equals(request.getMethod())) {
            AccessControl.rememberTarget(request, request.getParameter(TARGET_PARAM));
            return ActionResult.forward("/WEB-INF/pages/login.jsp");
        }

        String email = (String) request.getParameter(EMAIL_PARAM);
        String passwd = (String) request.getParameter(PASSWD_PARAM);

        Optional<User> user;
        try {
            user = this.userService.authenticate(email, passwd);
        } catch (ValidationException e) {
            user = Optional.empty();
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }

        // the account as the session keeps it; gone only if the user was deleted a moment ago
        Optional<Account> account;
        try {
            account = user.isPresent() ? this.userService.getAccount(user.get().getId()) : Optional.<Account>empty();
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }

        if (!account.isPresent()) {
            // the same message for an unknown email, a wrong password and an empty field
            request.setAttribute("login_failure", true);
            request.setAttribute("failure_message", "blog.loginfailed");
            return ActionResult.forward("/WEB-INF/pages/login.jsp");
        }

        SessionUser.logIn(request, account.get());
        // the page the user asked for before being sent here, or the post they want to comment on
        return AccessControl.takeTarget(request.getSession()).map(ActionResult::redirect).orElse(ActionResult.home());
    }

}
