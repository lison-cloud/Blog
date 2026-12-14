package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * The "Profile" tab of a user page: the card (name, login, avatar, registration date), the bio and
 * the numbers of the user's posts and comments that the viewer may see. An unknown user is 404.
 */
public class UserProfileAction
        implements Action {

    /** The request attribute with the numbers of the user's posts and comments (a dto.AuthorCounts) */
    static final String AUTHOR_COUNTS = "authorCounts";

    private final UserService userService;
    private final PostService postService;

    public UserProfileAction(UserService userService, PostService postService) {
        this.userService = userService;
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        return show(this.userService, this.postService, request, response, request.getParameter(USER_LOGIN),
                "/WEB-INF/pages/userProfile.jsp");
    }

    /**
     * Sets {@code user} and {@link #AUTHOR_COUNTS} for the user with this login, counted as the
     * request's viewer may see them, and forwards to the view; 404 for an unknown user. The member's
     * own home page shows the same.
     */
    static ActionResult show(UserService userService, PostService postService, HttpServletRequest request,
            HttpServletResponse response, String login, String view) throws ActionException {
        Optional<SessionUser> viewer = SessionUser.of(request);
        try {
            Optional<User> user = userService.getByLogin(login);
            if (!user.isPresent()) {
                return Action.notFound(response);
            }
            request.setAttribute("user", user.get());
            request.setAttribute(AUTHOR_COUNTS, postService.getAuthorCounts(user.get().getId(),
                    viewer.map(SessionUser::getId).orElse(0L), viewer.map(SessionUser::isAdmin).orElse(false)));
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (UserServiceException | PostServiceException e) {
            throw new ActionException(e);
        }
        return ActionResult.forward(view);
    }

}
