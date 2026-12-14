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
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;
import by.bsuir.blog.view.SidebarContent;

/**
 * Shows a post with its comments and the posts related to it (same category or a shared tag). A post
 * that does not exist, and a draft the user may not see ({@link PostVisibility}), is 404.
 */
public class PostDetailAction
        implements Action {

    /** The request attribute with the posts related to the shown one (a list of dto.Post) */
    static final String RELATED_POSTS = "relatedPosts";

    private final PostService postService;
    private final SidebarContent sidebar;

    public PostDetailAction(PostService postService, SidebarContent sidebar) {
        this.postService = postService;
        this.sidebar = sidebar;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String postSlug = (String) request.getParameter(SLUG_PARAM);

        Optional<Post> post;
        try {
            post = this.postService.getBySlug(postSlug);
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }

        // a draft is 404 for everyone but its author and admins, like a post that does not exist
        if (!post.isPresent() || !PostVisibility.isVisible(post.get(), SessionUser.of(request)))
            return Action.notFound(response);

        request.setAttribute("post", post.get());
        // after pinning or unpinning (PinPostAction)
        Notice.take(request);
        try {
            // only posts the public sees, also under a draft its author is reading
            request.setAttribute(RELATED_POSTS, this.postService.getRelated(post.get().getId()));
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException(e);
        }
        this.sidebar.addTo(request);
        return ActionResult.forward("/WEB-INF/pages/postDetail.jsp");
    }

}
