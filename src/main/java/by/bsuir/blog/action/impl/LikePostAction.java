package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.ReactionService;
import by.bsuir.blog.service.exception.ReactionServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * The logged-in member likes the post {@code postId}, or takes the like back (one instance of each,
 * registered as {@code likePost} and {@code unlikePost}, for members, by POST), and goes back to the
 * post's reactions (post/redirect/get). Only a post the public sees can be liked: a missing post, a
 * draft or a scheduled one is 404 (also for its author, who sees no button there), as is unliking a
 * post the member may not see. A second like, or unliking a post one does not like, changes nothing.
 */
public class LikePostAction
        implements Action {

    private final PostService postService;
    private final ReactionService reactionService;
    private final boolean like;

    /**
     * @param like
     *            true to like, false to take the like back
     */
    public LikePostAction(PostService postService, ReactionService reactionService, boolean like) {
        this.postService = postService;
        this.reactionService = reactionService;
        this.like = like;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        Optional<Post> post = ReactedPost.find(request, this.postService, user, this.like);
        if (!post.isPresent()) {
            return Action.notFound(response);
        }
        try {
            if (this.like) {
                this.reactionService.like(post.get().getId(), user.getId());
            } else {
                this.reactionService.unlike(post.get().getId(), user.getId());
            }
        } catch (ValidationException | ReactionServiceException e) {
            throw new ActionException(e);
        }
        return ReactedPost.backTo(post.get());
    }
}
