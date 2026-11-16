package by.bsuir.blog.action.impl;

import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.impl.UserServiceImpl;

public class LoginAction
        implements Action {

    private static Action instance;

    public static Action getInstance() {
        if (instance == null) {
            synchronized (LoginAction.class) {
                if (instance == null) {
                    instance = new LoginAction();
                }
            }
        }
        return instance;
    }

    private final UserService userService;

    private LoginAction() {
        this.userService = UserServiceImpl.getInstance();
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        HttpSession session = request.getSession();

        if (session.getAttribute(LOGIN_PARAM) != null) {
            return "/blog";
        }

        String email = (String) request.getParameter(EMAIL_PARAM);

        if (email == null) {
            return "/WEB-INF/pages/login.jsp";
        }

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

        // a new session id, so an id planted before the log-in is worth nothing afterwards
        request.changeSessionId();
        session.setAttribute(LOGIN_PARAM, user.get().getLogin());
        return "/blog";
    }

}
