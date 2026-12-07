package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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

        this.service.save(comment, 2);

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

}
