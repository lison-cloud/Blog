package by.bsuir.blog.security;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;

/**
 * Who may read a comment (decision 11): an approved comment is as public as its post; a comment
 * waiting for an admin's approval is visible only to its author (compared by user id) and to admins.
 * Actions that show comments filter them with it, and an action that acts on a comment answers 404
 * for one the user may not see, so that a waiting comment's existence is not revealed.
 */
public final class CommentVisibility {

    private CommentVisibility() {
    }

    /** True if the comment is approved, or the user (empty for anonymous) wrote it or is an admin */
    public static boolean isVisible(PostComment comment, Optional<SessionUser> user) {
        if (comment.isApproved()) {
            return true;
        }
        return user.isPresent() && (user.get().getId() == comment.getUserId() || user.get().isAdmin());
    }

    /** The comments the user may see, in their order */
    public static List<PostComment> visible(List<PostComment> comments, Optional<SessionUser> user) {
        return comments.stream().filter(comment -> isVisible(comment, user)).collect(Collectors.toList());
    }

    /** Leaves in the post only the comments the user may see; a post without comments is left as it is */
    public static Post keepVisible(Post post, Optional<SessionUser> user) {
        if (post.getComments() != null) {
            post.setComments(visible(post.getComments(), user));
        }
        return post;
    }
}
