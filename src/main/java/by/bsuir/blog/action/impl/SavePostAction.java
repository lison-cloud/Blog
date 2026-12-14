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
 * The logged-in member saves the post {@code postId} for later, or unsaves it (one instance of each,
 * registered as {@code savePost} and {@code unsavePost}, for members, by POST), and goes back to the
 * post's buttons (post/redirect/get). As with likes ({@link LikePostAction}), only a post the public
 * sees can be saved: a missing post, a draft or a scheduled one is 404, as is unsaving a post the
 * member may not see. Saving twice, or unsaving a post that is not saved, changes nothing.
 */
public class SavePostAction
        implements Action {

    private final PostService postService;
    private final ReactionService reactionService;
    private final boolean save;

    /**
     * @param save
     *            true to save, false to unsave
     */
    public SavePostAction(PostService postService, ReactionService reactionService, boolean save) {
        this.postService = postService;
        this.reactionService = reactionService;
        this.save = save;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        SessionUser user = SessionUser.current(request);
        Optional<Post> post = ReactedPost.find(request, this.postService, user, this.save);
        if (!post.isPresent()) {
            return Action.notFound(response);
        }
        try {
            if (this.save) {
                this.reactionService.save(post.get().getId(), user.getId());
            } else {
                this.reactionService.unsave(post.get().getId(), user.getId());
            }
        } catch (ValidationException | ReactionServiceException e) {
            throw new ActionException(e);
        }
        return ReactedPost.backTo(post.get());
    }
}
