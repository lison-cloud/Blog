package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * Pins the post {@code postId} to the top of the feed, or unpins it (one instance of each, registered
 * as {@code pinPost} and {@code unpinPost}, for admins only, by POST), and goes back to the post with
 * a notice. A missing post is 404. Any post may be pinned, a draft or a scheduled one too: the feed
 * lists it first once the public may see it.
 */
public class PinPostAction
        implements Action {

    private final PostService postService;
    private final boolean pinned;

    /**
     * @param pinned
     *            true to pin, false to unpin
     */
    public PinPostAction(PostService postService, boolean pinned) {
        this.postService = postService;
        this.pinned = pinned;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long postId = Action.idParameter(request, POST_ID);
        if (postId == 0) {
            return Action.notFound(response);
        }
        Optional<Post> post;
        try {
            post = this.postService.getById(postId);
            if (!post.isPresent() || !this.postService.setPinned(postId, this.pinned)) {
                return Action.notFound(response);
            }
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException(e);
        }
        Notice.flash(request, Notice.success(this.pinned ? "blog.postpinned" : "blog.postunpinned",
                post.get().getTitle()));
        return ActionResult.redirect("/controller?action=postDetail&" + SLUG_PARAM + "="
                + PostEditor.encode(post.get().getSlug()));
    }
}
