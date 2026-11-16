package by.bsuir.blog.action.impl;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.impl.UserServiceImpl;

public class SignUpAction
        implements Action {

    private static Action instance;

    public static Action getInstance() {
        if (instance == null) {
            synchronized (SignUpAction.class) {
                if (instance == null) {
                    instance = new SignUpAction();
                }
            }
        }
        return instance;
    }

    private final UserService userService;

    private SignUpAction() {
        this.userService = UserServiceImpl.getInstance();
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        HttpSession session = request.getSession();

        if (session.getAttribute(LOGIN_PARAM) != null) {
            return "/blog";
        }

        String email = (String) request.getParameter(EMAIL_PARAM);

        if(email==null) {
            return "/WEB-INF/pages/signUp.jsp";
        }

        String login = (String) request.getParameter(LOGIN_PARAM);
        String passwd = (String) request.getParameter(PASSWD_PARAM);
        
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
        request.changeSessionId();
        session.setAttribute(LOGIN_PARAM, user.getLogin());
        return "/blog";
    }

    private String failure(HttpServletRequest request, String messageKey) {
        request.setAttribute("signup_failure", true);
        request.setAttribute("failure_message", messageKey);
        return "/WEB-INF/pages/signUp.jsp";
    }
}
