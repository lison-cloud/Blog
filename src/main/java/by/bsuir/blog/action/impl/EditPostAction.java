package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Shows the editor filled with the post named by {@code postSlug}, to its author only: an unknown
 * post is 404, another member's 403 (admins too: they may delete a post, not rewrite it). The form
 * goes to {@link UpdatePostAction}.
 */
public class EditPostAction
        implements Action {

    private final PostService postService;
    private final CategoryService categoryService;

    public EditPostAction(PostService postService, CategoryService categoryService) {
        this.postService = postService;
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);

        Optional<Post> post;
        try {
            post = this.postService.getBySlug(request.getParameter(SLUG_PARAM));
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        // someone else's draft is 404, as on its page, so that its existence is not revealed
        if (!post.isPresent() || !PostVisibility.isVisible(post.get(), Optional.of(user))) {
            return Action.notFound(response);
        }
        if (!user.isAuthor(post.get().getUserLogin())) {
            return Action.forbidden(response);
        }
        return PostEditor.show(request, this.categoryService, post.get(), null);
    }

}
