package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;

class CommentVisibilityTest {

    private static final SessionUser AUTHOR = new SessionUser(6, "newbie", "user");
    private static final SessionUser OTHER = new SessionUser(7, "other", "user");
    private static final SessionUser WRITER = new SessionUser(2, "writer", "writer");
    private static final SessionUser ADMIN = new SessionUser(1, "admin", "admin");

    private static PostComment comment(long userId, boolean approved, String text) {
        PostComment comment = new PostComment();
        comment.setUserId(userId);
        comment.setApproved(approved);
        comment.setText(text);
        return comment;
    }

    @Test
    void testAnApprovedCommentIsVisibleToEveryone() {
        PostComment approved = comment(AUTHOR.getId(), true, "x");
        assertTrue(CommentVisibility.isVisible(approved, Optional.empty()));
        assertTrue(CommentVisibility.isVisible(approved, Optional.of(OTHER)));
    }

    @Test
    void testAWaitingCommentIsVisibleToItsAuthorAndAdminsOnly() {
        PostComment waiting = comment(AUTHOR.getId(), false, "x");
        assertFalse(CommentVisibility.isVisible(waiting, Optional.empty()));
        assertFalse(CommentVisibility.isVisible(waiting, Optional.of(OTHER)));
        assertFalse(CommentVisibility.isVisible(waiting, Optional.of(WRITER)), "writers do not moderate");
        assertTrue(CommentVisibility.isVisible(waiting, Optional.of(AUTHOR)));
        assertTrue(CommentVisibility.isVisible(waiting, Optional.of(ADMIN)));
        // by id: a login that later belongs to someone else does not show it to them
        assertFalse(CommentVisibility.isVisible(waiting, Optional.of(new SessionUser(8, "newbie", "user"))));
    }

    @Test
    void testKeepVisibleFiltersThePostsCommentsInTheirOrder() {
        Post post = new Post();
        post.setComments(Arrays.asList(comment(OTHER.getId(), true, "a"), comment(AUTHOR.getId(), false, "b"),
                comment(OTHER.getId(), false, "c"), comment(WRITER.getId(), true, "d")));

        assertSame(post, CommentVisibility.keepVisible(post, Optional.of(AUTHOR)));

        assertEquals(Arrays.asList("a", "b", "d"),
                post.getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        Post none = new Post();
        assertSame(none, CommentVisibility.keepVisible(none, Optional.empty()));
    }
}
