package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Saves a new post by the logged-in writer. A failure shows the editor again with what was typed
 * and a message; success goes to the post, or for a draft to the author's list of posts.
 */
public class SendPostAction
        implements Action {

    private final PostService postService;
    private final CategoryService categoryService;

    public SendPostAction(PostService postService, CategoryService categoryService) {
        this.postService = postService;
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        String login = SessionUser.current(request).getLogin();

        Post post = PostEditor.read(request, this.categoryService);
        post.setUserLogin(login);
        if (PostEditor.hasBadDate(request)) {
            return PostEditor.show(request, this.categoryService, post, PostEditor.BAD_DATE);
        }
        try {
            this.postService.save(post);
        } catch (TitleTakenException e) {
            return PostEditor.show(request, this.categoryService, post, "blog.titletaken");
        } catch (ValidationException e) {
            return PostEditor.show(request, this.categoryService, post, "blog.postinvalid");
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        return PostEditor.afterSave(post, login);
    }

}
