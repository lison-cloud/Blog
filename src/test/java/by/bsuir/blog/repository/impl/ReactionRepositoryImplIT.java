package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.entities.LikeCountRow;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.ReactionRepository;
import by.bsuir.blog.repository.exception.RepositoryException;

/** {@link ReactionRepositoryImpl} on MySQL: likes (S14) */
class ReactionRepositoryImplIT {

    private static final Timestamp FIRST = Timestamp.valueOf("2026-12-01 10:00:00");
    private static final Timestamp LATER = Timestamp.valueOf("2026-12-02 10:00:00");
    private static final String COUNT_LIKES = "SELECT COUNT(*) FROM blog.post_like";

    private IntegrationDatabase db;
    private ReactionRepository reactions;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.reactions = new ReactionRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    @Test
    void testAMemberLikesAPostOnceAndTheFirstDateStays() throws Exception {
        this.reactions.addLike(3, 6, FIRST);
        this.reactions.addLike(3, 6, LATER);

        assertEquals(1, this.db.count(COUNT_LIKES));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_like WHERE pl_createdAt = ?", FIRST));
    }

    @Test
    void testAMissingPostOrMemberIsRefusedByTheForeignKeys() throws Exception {
        assertThrows(RepositoryException.class, () -> this.reactions.addLike(999, 6, FIRST));
        assertThrows(RepositoryException.class, () -> this.reactions.addLike(3, 999, FIRST));
        assertEquals(0, this.db.count(COUNT_LIKES));
    }

    @Test
    void testTheReactionsOfAPostInOneStatement() throws Exception {
        this.reactions.addLike(3, 6, FIRST);
        this.reactions.addLike(3, 2, FIRST);
        this.reactions.addLike(4, 6, FIRST);
        this.db.statements();

        Reactions andrey = this.reactions.getReactions(3, 6);

        assertEquals(1, this.db.statements());
        assertEquals(2, andrey.getLikes());
        assertTrue(andrey.isLiked());
        assertFalse(this.reactions.getReactions(3, 3).isLiked());
        assertFalse(this.reactions.getReactions(3, 0).isLiked(), "an anonymous reader");
        assertEquals(0, this.reactions.getReactions(1, 6).getLikes());
    }

    @Test
    void testTheLikesOfAListPageInOneInQuery() throws Exception {
        this.reactions.addLike(3, 6, FIRST);
        this.reactions.addLike(3, 2, FIRST);
        this.reactions.addLike(4, 6, FIRST);
        this.db.statements();

        Map<Long, Long> counts = this.reactions.countLikesByPostIds(Arrays.asList(1L, 3L, 4L)).stream()
                .collect(Collectors.toMap(LikeCountRow::getPostId, LikeCountRow::getTotal));

        assertEquals(1, this.db.statements());
        assertEquals(Map.of(3L, 2L, 4L, 1L), counts);
        assertTrue(this.reactions.countLikesByPostIds(Collections.<Long>emptyList()).isEmpty());
        assertEquals(0, this.db.statements(), "no posts, no query");
    }

    @Test
    void testUnlikeAndRemoveByPostId() throws Exception {
        this.reactions.addLike(3, 6, FIRST);
        this.reactions.addLike(3, 2, FIRST);
        this.reactions.addLike(4, 6, FIRST);

        this.reactions.removeLike(3, 6);
        this.reactions.removeLike(3, 6);
        assertEquals(2, this.db.count(COUNT_LIKES));
        this.reactions.removeByPostId(3);
        assertEquals(1, this.db.count(COUNT_LIKES));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_like WHERE pl_p_id = 4"));
    }

    @Test
    void testAPostWithLikesCannotBeDeletedBeforeThem() throws Exception {
        // post 2 has neither comments nor, once they are gone, tag links: only the like holds it
        this.db.execute("DELETE FROM blog.post_tag WHERE pt_p_id = 2");
        this.reactions.addLike(2, 6, FIRST);

        // ON DELETE NO ACTION: PostService.delete removes the likes first
        assertThrows(SQLException.class, () -> this.db.execute("DELETE FROM blog.post WHERE p_id = 2"));
        this.reactions.removeByPostId(2);
        assertEquals(1, this.db.execute("DELETE FROM blog.post WHERE p_id = 2"));
    }

    @Test
    void testBookmarksAreKeptOnceReadWithTheReactionsAndDeletedWithThePost() throws Exception {
        this.reactions.addBookmark(3, 6, FIRST);
        this.reactions.addBookmark(3, 6, LATER);
        this.reactions.addBookmark(4, 6, FIRST);
        this.reactions.addLike(3, 2, FIRST);

        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.bookmark"));
        Reactions andrey = this.reactions.getReactions(3, 6);
        assertTrue(andrey.isSaved());
        assertFalse(andrey.isLiked());
        assertEquals(1, andrey.getLikes());
        assertFalse(this.reactions.getReactions(3, 2).isSaved(), "writer's like is no bookmark");

        this.reactions.removeBookmark(4, 6);
        this.reactions.removeByPostId(3);
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.bookmark"));
        assertEquals(0, this.db.count(COUNT_LIKES));
    }
}
