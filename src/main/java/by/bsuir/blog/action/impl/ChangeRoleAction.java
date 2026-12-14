package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.RoleChangeRefusedException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * Gives a user another role (POST by an admin, from the list of users: {@code userId}, {@code role}
 * and the list's {@code page}), and goes back to the list with a notice. The safeguards of
 * {@code UserService.changeRole} (not one's own admin role, not the last admin) are reported as a
 * notice; an unknown user or role is 404. The user's sessions get the new role on their next request.
 */
public class ChangeRoleAction
        implements Action {

    private final UserService userService;

    public ChangeRoleAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long userId = Action.idParameter(request, USER_ID);
        if (userId == 0) {
            return Action.notFound(response);
        }
        Optional<String> login;
        try {
            login = this.userService.changeRole(SessionUser.current(request).getId(), userId,
                    request.getParameter(ROLE_PARAM));
        } catch (RoleChangeRefusedException e) {
            Notice.flash(request, Notice.failure(e.getReason() == RoleChangeRefusedException.Reason.OWN_ROLE
                    ? "blog.admin.ownrole" : "blog.admin.lastadmin"));
            return AdminUsersAction.listPage(request);
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (UserServiceException e) {
            throw new ActionException(e);
        }
        if (!login.isPresent()) {
            return Action.notFound(response);
        }
        Notice.flash(request, Notice.success("blog.admin.rolechanged", login.get()));
        return AdminUsersAction.listPage(request);
    }
}
