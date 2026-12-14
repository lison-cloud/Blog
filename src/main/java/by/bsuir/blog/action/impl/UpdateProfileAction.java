package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/** Sets the logged-in member's name, surname and bio (POST, from the settings page) */
public class UpdateProfileAction
        implements Action {

    private final UserService userService;

    public UpdateProfileAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        try {
            this.userService.updateProfile(SessionUser.current(request).getId(), request.getParameter(NAME_PARAM),
                    request.getParameter(SURNAME_PARAM), request.getParameter(BIO_PARAM));
        } catch (ValidationException e) {
            return SettingsAction.failure(this.userService, request, response, "profile", "blog.profileinvalid");
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }
        Notice.flash(request, Notice.success("blog.profilesaved"));
        return SettingsAction.PAGE;
    }
}
