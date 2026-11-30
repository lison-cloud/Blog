package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;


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
        comment.setUserLogin("alexey");
        comment.setText("Спасибо");

        this.service.save(comment, 2);

        PostCommentEntity stored = this.comments.getByPostId(2).get(0);
        assertEquals("Спасибо", stored.getText());
    }

}
