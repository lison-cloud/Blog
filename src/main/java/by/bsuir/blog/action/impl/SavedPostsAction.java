package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * The logged-in member's saved posts (S14, {@code saved}, for members, by GET): a private list, the
 * newest saved first, paginated and filtered by language like the reading lists, of the posts the
 * member may still see. It always shows the session's member's own list (no parameter names another
 * member), and is never stored by a shared cache.
 */
public class SavedPostsAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/saved.jsp");

    private final PostService postService;

    public SavedPostsAction(PostService postService) {
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        Optional<Page<Post>> page;
        try {
            page = this.postService.getSavedPost(user.getId(), Action.languageParameter(request),
                    Action.pageParameter(request));
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException(e);
        }
        if (!page.isPresent()) {
            return Action.notFound(response);
        }
        // what a member reads later is nobody else's business, not even a proxy's
        response.setHeader("Cache-Control", "private, no-store");
        PostList.show(request, page.get());
        return VIEW;
    }
}
