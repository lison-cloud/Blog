package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/** The "Posts" tab of a user page, a page at a time; an unknown user and a page that does not exist are 404 */
public class UserPostAction
        implements Action {

    private final PostService postService;
    private final UserService userService;

    public UserPostAction(PostService postService, UserService userService) {
        this.postService = postService;
        this.userService = userService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String login = SessionUser.of(request).map(SessionUser::getLogin).orElse(null);

        String userLogin = (String) request.getParameter(USER_LOGIN);

        Optional<User> user;
        Optional<Page<Post>> page;
        int number = Action.pageParameter(request);
        String language = Action.languageParameter(request);

        try {
            user = this.userService.getByLogin(userLogin);
            if (!user.isPresent())
                return Action.notFound(response);

            // the author sees their drafts too
            if (user.get().getLogin().equals(login))
                page = this.postService.getUserPost(login, language, number);
            else
                page = this.postService.getPublishedUserPost(userLogin, language, number);
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (UserServiceException | PostServiceException e) {
            throw new ActionException(e);
        }

        if (!page.isPresent()) {
            return Action.notFound(response);
        }
        request.setAttribute("user", user.get());
        PostList.show(request, page.get());
        return ActionResult.forward("/WEB-INF/pages/userPost.jsp");
    }

}
