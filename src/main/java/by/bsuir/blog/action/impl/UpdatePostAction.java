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
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Saves the edited post named by {@code postId}. The author check is made here, on the stored post,
 * whatever the form says: an unknown id is 404, another member's post 403. The slug stays as it is,
 * so links to the post keep working. Failures show the editor again; success goes to the post, or
 * for a draft to the author's list.
 */
public class UpdatePostAction
        implements Action {

    private final PostService postService;
    private final CategoryService categoryService;

    public UpdatePostAction(PostService postService, CategoryService categoryService) {
        this.postService = postService;
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        long postId = Action.idParameter(request, POST_ID);
        if (postId == 0) {
            return Action.notFound(response);
        }

        Optional<Post> stored;
        try {
            stored = this.postService.getById(postId);
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException(e);
        }
        // someone else's draft is 404, as on its page, so that its existence is not revealed
        if (!stored.isPresent() || !PostVisibility.isVisible(stored.get(), Optional.of(user))) {
            return Action.notFound(response);
        }
        if (!user.isAuthor(stored.get().getUserLogin())) {
            return Action.forbidden(response);
        }

        Post post = PostEditor.read(request, this.categoryService);
        post.setId(postId);
        post.setSlug(stored.get().getSlug());
        post.setUserLogin(stored.get().getUserLogin());
        if (PostEditor.hasBadDate(request)) {
            return PostEditor.show(request, this.categoryService, post, PostEditor.BAD_DATE);
        }
        try {
            this.postService.update(post);
        } catch (TitleTakenException e) {
            return PostEditor.show(request, this.categoryService, post, "blog.titletaken");
        } catch (ValidationException e) {
            return PostEditor.show(request, this.categoryService, post, "blog.postinvalid");
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        return PostEditor.afterSave(post, user.getLogin());
    }

}
