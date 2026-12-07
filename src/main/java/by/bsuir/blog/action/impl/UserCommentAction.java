package by.bsuir.blog.action.impl;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.security.CommentVisibility;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * The "Comments" tab of a user page: the posts the user commented on, each once, with the user's
 * comments on it. A draft is listed only for a viewer who may open it ({@link PostVisibility}); an
 * unknown user is 404.
 */
public class UserCommentAction
        implements Action {

    private final PostService postService;
    private final UserService userService;

    public UserCommentAction(PostService postService, UserService userService) {
        this.postService = postService;
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String userLogin = (String) request.getParameter(USER_LOGIN);

        List<Post> posts;
        Optional<User> user;
        try {
            user = this.userService.getByLogin(userLogin);
            if (!user.isPresent())
                return Action.notFound(response);
            // drafts only for the viewers who may open them; the others would get 404 from the link.
            // Comments waiting for approval only for their author and admins, and a post only with a
            // comment the viewer may see.
            Optional<SessionUser> viewer = SessionUser.of(request);
            posts = this.postService.getWithUserComment(user.get().getId()).stream()
                    .filter(post -> PostVisibility.isVisible(post, viewer))
                    .map(post -> CommentVisibility.keepVisible(post, viewer))
                    .filter(post -> !post.getComments().isEmpty())
                    .collect(Collectors.toList());
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (UserServiceException | PostServiceException e) {
            throw new ActionException(e);
        }

        request.setAttribute("user", user.get());
        request.setAttribute("posts", posts);
        return ActionResult.forward("/WEB-INF/pages/userComment.jsp");
    }
}
