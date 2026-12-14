package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Post;

class PostVisibilityTest {

    private static final Optional<SessionUser> ANONYMOUS = Optional.empty();
    private static final Optional<SessionUser> AUTHOR = Optional.of(new SessionUser(1, "anna", SessionUser.WRITER));
    private static final Optional<SessionUser> OTHER_WRITER = Optional.of(new SessionUser(2, "boris", SessionUser.WRITER));
    private static final Optional<SessionUser> MEMBER = Optional.of(new SessionUser(3, "carl", "user"));
    private static final Optional<SessionUser> ADMIN = Optional.of(new SessionUser(4, "admin", SessionUser.ADMIN));

    private static Post post(boolean published) {
        Post post = new Post();
        post.setUserLogin("anna");
        post.setPublished(published);
        return post;
    }

    @Test
    void testPublishedPostIsVisibleToEveryone() {
        for (Optional<SessionUser> user : Arrays.asList(ANONYMOUS, AUTHOR, OTHER_WRITER, MEMBER, ADMIN)) {
            assertTrue(PostVisibility.isVisible(post(true), user), String.valueOf(user));
        }
    }

    @Test
    void testDraftIsVisibleToItsAuthorAndAdmins() {
        assertTrue(PostVisibility.isVisible(post(false), AUTHOR));
        assertTrue(PostVisibility.isVisible(post(false), ADMIN));
    }

    @Test
    void testDraftIsHiddenFromEveryoneElse() {
        assertFalse(PostVisibility.isVisible(post(false), ANONYMOUS));
        assertFalse(PostVisibility.isVisible(post(false), OTHER_WRITER));
        assertFalse(PostVisibility.isVisible(post(false), MEMBER));
    }

    private static Post scheduled() {
        Post post = post(true);
        post.setScheduled(true);
        return post;
    }

    @Test
    void testScheduledPostIsVisibleToItsAuthorAndAdminsOnly() {
        assertTrue(PostVisibility.isVisible(scheduled(), AUTHOR));
        assertTrue(PostVisibility.isVisible(scheduled(), ADMIN));
        assertFalse(PostVisibility.isVisible(scheduled(), ANONYMOUS));
        assertFalse(PostVisibility.isVisible(scheduled(), OTHER_WRITER));
        assertFalse(PostVisibility.isVisible(scheduled(), MEMBER));
    }
}
