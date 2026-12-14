package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.service.PostCommentService;

/** {@link PostCommentServiceImpl} on the real repositories and MySQL */
class PostCommentServiceImplIT {

    private IntegrationDatabase db;
    private PostCommentRepository comments;
    private PostCommentService service;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.comments = new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.service = new PostCommentServiceImpl(this.comments);
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    @Test
    void testSaveStoresTheCommentOnThatPost() throws Exception {
        PostComment comment = new PostComment();
        comment.setUserId(3);
        comment.setText("Спасибо");

        this.service.save(comment, 2, true);

        PostCommentEntity stored = this.comments.getByPostId(2).get(0);
        assertEquals("Спасибо", stored.getText());
        assertEquals(3, stored.getUserId());
        PostComment shown = this.service.getPostComment(2).get(0);
        assertEquals("alexey", shown.getUserLogin());
        assertEquals(3, shown.getUserId());
    }

    @Test
    void testGetByIdGivesTheAuthorsIdAndLogin() throws Exception {
        PostComment comment = this.service.getById(3).get();

        assertEquals(2, comment.getUserId());
        assertEquals("writer", comment.getUserLogin());
        assertFalse(this.service.getById(999).isPresent());
    }

    /** Seeded comment 3: by writer on post 4, never edited */
    @Test
    void testUpdateChangesTheTextAndDatesItKeepingTheRest() throws Exception {
        PostComment before = this.service.getById(3).get();
        assertNull(before.getUpdatedAt());

        assertTrue(this.service.update(3, "Отличная статья, спасибо! Дополню позже."));

        PostComment after = this.service.getById(3).get();
        assertEquals("Отличная статья, спасибо! Дополню позже.", after.getText());
        assertNotNull(after.getUpdatedAt());
        assertEquals(before.getPublishedAt(), after.getPublishedAt());
        assertEquals(2, after.getUserId());
        assertEquals(4, after.getPostId());
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_updatedAt IS NOT NULL"));
        assertFalse(this.service.update(999, "nothing to change"));
    }


    /** A comment by the user with this id, as SendCommentAction makes it */
    private static PostComment by(long userId, String text) {
        PostComment comment = new PostComment();
        comment.setUserId(userId);
        comment.setText(text);
        return comment;
    }

    /**
     * Decision 11 on MySQL: alexey (3, a writer in the seed, here treated as an untrusted member) has
     * no comment, so his first one waits; once it is approved his next one appears at once, and a
     * trusted author's first comment never waits
     */
    @Test
    void testAMembersCommentsWaitUntilTheFirstIsApproved() throws Exception {
        assertTrue(this.service.save(by(3, "first"), 2, false));
        assertTrue(this.service.save(by(3, "second"), 2, false));
        assertFalse(this.service.save(by(5, "a trusted author's first"), 2, true));
        assertFalse(this.service.save(by(6, "Andrey2008 has approved comments"), 2, false));
        this.db.statements();

        Page<PostComment> queue = this.service.getWaiting(1).get();

        assertEquals(2, this.db.statements(), "the count and the page");
        assertEquals(Arrays.asList("first", "second"),
                queue.getItems().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertEquals("The most interesting C# / .NET blogs and websites", queue.getItems().get(0).getPostTitle());
        assertEquals("599503", queue.getItems().get(0).getPostSlug());

        assertEquals("alexey", this.service.approve(queue.getItems().get(0).getId()).get().getUserLogin());
        assertFalse(this.service.save(by(3, "third"), 2, false), "appears at once");
        assertEquals(Arrays.asList("second"), this.service.getWaiting(1).get().getItems().stream()
                .map(PostComment::getText).collect(Collectors.toList()));
        assertTrue(this.service.deleteWaiting(queue.getItems().get(1).getId()).isPresent());
        assertTrue(this.service.getWaiting(1).get().getItems().isEmpty());
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_approved = 0"));
    }

    @Test
    void testEditingAnApprovedCommentKeepsItApproved() throws Exception {
        assertTrue(this.service.update(1, "Cool, edited later"));

        assertTrue(this.comments.find(1).get().isApproved());
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_approved = 0"));
    }
}
