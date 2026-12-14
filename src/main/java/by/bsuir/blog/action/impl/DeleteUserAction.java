package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserHasContentException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * Deletes a user who has written nothing (POST by an admin, from the list of users: {@code userId}),
 * and goes back to the list with a notice. A user with posts or comments is refused
 * ({@code UserHasContentException}) with a notice that says to remove their content first; an admin
 * cannot delete themselves (so the last admin is never deleted either); an unknown user is 404. The
 * deleted user's sessions end at their next request.
 */
public class DeleteUserAction
        implements Action {

    private final UserService userService;

    public DeleteUserAction(UserService userService) {
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long userId = Action.idParameter(request, USER_ID);
        if (userId == 0) {
            return Action.notFound(response);
        }
        if (userId == SessionUser.current(request).getId()) {
            Notice.flash(request, Notice.failure("blog.admin.ownaccount"));
            return AdminUsersAction.listPage(request);
        }
        Optional<Account> account = Optional.empty();
        try {
            account = this.userService.getAccount(userId);
            if (!account.isPresent()) {
                return Action.notFound(response);
            }
            User user = new User();
            user.setId(userId);
            this.userService.delete(user);
        } catch (UserHasContentException e) {
            Notice.flash(request, Notice.failure("blog.admin.hascontent", account.get().getLogin()));
            return AdminUsersAction.listPage(request);
        } catch (ValidationException | UserServiceException e) {
            throw new ActionException(e);
        }
        Notice.flash(request, Notice.success("blog.admin.userdeleted", account.get().getLogin()));
        return AdminUsersAction.listPage(request);
    }
}
