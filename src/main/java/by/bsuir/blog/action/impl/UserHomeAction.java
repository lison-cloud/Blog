package by.bsuir.blog.action.impl;

import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.impl.UserServiceImpl;

public class UserHomeAction
        implements Action {

    private static Action instance;

    public static Action getInstance() {
        if (instance == null) {
            synchronized (UserHomeAction.class) {
                if (instance == null) {
                    instance = new UserHomeAction();
                }
            }
        }
        return instance;
    }

    private final UserService userService;

    private UserHomeAction() {
        this.userService = UserServiceImpl.getInstance();
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String userLogin = (String) request.getSession().getAttribute(LOGIN_PARAM);
        if (userLogin == null) {
            return "/blog/controller?action=login";
        }

        Optional<User> user;
        try {
            user = this.userService.getByLogin(userLogin);
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }

        if (!user.isPresent())
            return Action.notFound(response);

        request.setAttribute("user", user.get());
        return "/WEB-INF/pages/userHome.jsp";
    }
}