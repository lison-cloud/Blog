package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.security.PostVisibility;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/** What the like and bookmark actions share: the post they act on, and where they go after */
final class ReactedPost {

    /** The anchor of the post page's like and save buttons */
    static final String ANCHOR = "#reactions";

    private ReactedPost() {
    }

    /**
     * The post named by {@code postId}, if the member may react to it: one they may see, and for a
     * new like or bookmark ({@code adding}) one the public sees (published, not scheduled); else
     * empty, which the actions answer with 404, so that a draft's existence is not revealed
     */
    static Optional<Post> find(HttpServletRequest request, PostService postService, SessionUser user,
            boolean adding) throws ActionException {
        long postId = Action.idParameter(request, Action.POST_ID);
        if (postId == 0) {
            return Optional.empty();
        }
        Optional<Post> post;
        try {
            post = postService.getById(postId);
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException(e);
        }
        if (!post.isPresent() || !PostVisibility.isVisible(post.get(), Optional.of(user))) {
            return Optional.empty();
        }
        if (adding && (!post.get().isPublished() || post.get().isScheduled())) {
            return Optional.empty();
        }
        return post;
    }

    /** Back to the post's buttons, at its readable address */
    static ActionResult backTo(Post post) {
        return ActionResult.redirect(Routes.post(post.getSlug()) + ANCHOR);
    }
}
