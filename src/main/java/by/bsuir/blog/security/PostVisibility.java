package by.bsuir.blog.security;

import java.util.Optional;

import by.bsuir.blog.dto.Post;

/**
 * Who may read a post: a published post is public once its publication date has come; a draft, and a
 * scheduled post (published with a later date), is visible only to its author and to admins. Actions that show a post, or act on it by its slug, answer 404 for a draft the user may not
 * see, not 403, so that a draft's existence is not revealed.
 */
public final class PostVisibility {

    private PostVisibility() {
    }

    /**
     * True if the post is published and not scheduled, or the user (empty for anonymous) wrote it or
     * is an admin
     */
    public static boolean isVisible(Post post, Optional<SessionUser> user) {
        if (post.isPublished() && !post.isScheduled()) {
            return true;
        }
        return user.isPresent() && (user.get().isAuthor(post.getUserLogin()) || user.get().isAdmin());
    }
}
