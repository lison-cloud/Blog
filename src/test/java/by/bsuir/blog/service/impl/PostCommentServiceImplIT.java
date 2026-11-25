package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Timestamp;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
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
        this.service = new PostCommentServiceImpl(new PostRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                this.comments);
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    @Test
    void testSaveBySlugStoresTheCommentOnThatPost() throws Exception {
        PostComment comment = new PostComment();
        comment.setUserLogin("alexey");
        comment.setText("Спасибо");

        this.service.save(comment, "599503");

        PostCommentEntity stored = this.comments.getByPostIdAndUserLogin(2, "alexey").get(0);
        assertEquals("Спасибо", stored.getText());
    }

    @Test
    void testUpdateChangesTheTextAndKeepsPostAuthorAndDate() throws Exception {
        PostComment edited = new PostComment();
        edited.setId(2);
        edited.setText("Edited");

        this.service.update(edited);

        PostCommentEntity stored = this.comments.find(2).get();
        assertEquals("Edited", stored.getText());
        assertEquals(3, stored.getPostId());
        assertEquals("Andrey2008", stored.getUserLogin());
        assertEquals(Timestamp.valueOf("2022-01-02 10:15:00"), stored.getPublishedAt());
    }

}
