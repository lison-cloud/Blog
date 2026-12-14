package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.repository.FakeReactionRepository;
import by.bsuir.blog.service.ReactionService;
import by.bsuir.blog.service.exception.ValidationException;

class ReactionServiceImplTest {

    /** Now, with a fraction of a second that a DATETIME cannot hold */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T12:30:45.700Z"), ZoneOffset.UTC);

    private final FakeReactionRepository reactions = new FakeReactionRepository();
    private final ReactionService service = new ReactionServiceImpl(this.reactions, CLOCK);

    @Test
    void testALikeIsDatedNowInWholeSecondsAndCountedOnce() throws Exception {
        this.service.like(7, 3);
        this.service.like(7, 3);
        this.service.like(7, 4);

        assertEquals(Instant.parse("2026-06-01T12:30:45Z"), this.reactions.likes().get(0).at.toInstant());
        Reactions seen = this.service.getReactions(7, 3);
        assertEquals(2, seen.getLikes());
        assertTrue(seen.isLiked());
        assertFalse(this.service.getReactions(7, 5).isLiked());
        assertFalse(this.service.getReactions(7, 0).isLiked(), "an anonymous reader likes nothing");
    }

    @Test
    void testUnlikeTakesTheLikeBack() throws Exception {
        this.service.like(7, 3);
        this.service.unlike(7, 3);
        this.service.unlike(7, 3);

        assertEquals(0, this.service.getReactions(7, 3).getLikes());
    }

    @Test
    void testIdsMustBePositive() {
        assertThrows(ValidationException.class, () -> this.service.like(0, 3));
        assertThrows(ValidationException.class, () -> this.service.like(7, 0));
        assertThrows(ValidationException.class, () -> this.service.unlike(-1, 3));
        assertThrows(ValidationException.class, () -> this.service.getReactions(0, 3));
        assertTrue(this.reactions.likes().isEmpty());
    }

    @Test
    void testABookmarkIsDatedNowAndKeptOnce() throws Exception {
        this.service.save(7, 3);
        this.service.save(7, 3);

        assertEquals(1, this.reactions.bookmarks().size());
        assertEquals(Instant.parse("2026-06-01T12:30:45Z"), this.reactions.bookmarks().get(0).at.toInstant());
        assertTrue(this.service.getReactions(7, 3).isSaved());
        assertFalse(this.service.getReactions(7, 4).isSaved(), "another member's bookmark is not theirs");
        this.service.unsave(7, 3);
        assertFalse(this.service.getReactions(7, 3).isSaved());
        assertThrows(ValidationException.class, () -> this.service.save(7, 0));
    }
}
