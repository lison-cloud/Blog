package by.bsuir.blog.action.impl;

import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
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
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        if (SessionUser.of(request).isPresent()) {
            return "/blog";
        }

        // GET shows the form; only a POST logs in
        if (!AccessRule.POST.equals(request.getMethod())) {
            return "/WEB-INF/pages/login.jsp";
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

        if (!user.isPresent()) {
            // the same message for an unknown email, a wrong password and an empty field
            request.setAttribute("login_failure", true);
            request.setAttribute("failure_message", "blog.loginfailed");
            return "/WEB-INF/pages/login.jsp";
        }

        SessionUser.logIn(request, user.get());
        return this.target(request.getSession());
    }

    /**
     * The page an anonymous user asked for before the controller sent them here (see
     * {@link AccessControl#TARGET_ATTRIBUTE}), else the home page. The controller built it from the
     * request's own URI, so it is a page of this application.
     */
    private String target(HttpSession session) {
        Object target = session.getAttribute(AccessControl.TARGET_ATTRIBUTE);
        session.removeAttribute(AccessControl.TARGET_ATTRIBUTE);
        return target instanceof String && ((String) target).startsWith("/blog/") ? (String) target : "/blog";
    }

}
