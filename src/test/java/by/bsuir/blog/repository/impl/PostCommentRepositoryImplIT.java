package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.exception.RepositoryException;

/**
 * {@link PostCommentRepositoryImpl} on MySQL. The seed has three comments: 1 by Andrey2008 on post 1,
 * 2 by Andrey2008 on post 3 and 3 by writer on post 4.
 */
class PostCommentRepositoryImplIT {

    private IntegrationDatabase db;
    private PostCommentRepository comments;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.comments = new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private static List<String> texts(List<PostCommentEntity> comments) {
        return comments.stream().map(PostCommentEntity::getText).collect(Collectors.toList());
    }

    private static PostCommentEntity comment(long postId, String login, String text) {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setPostId(postId);
        comment.setUserLogin(login);
        comment.setText(text);
        comment.setPublishedAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        return comment;
    }

    @Test
    void testFindReadsEveryColumn() throws Exception {
        PostCommentEntity comment = this.comments.find(3).get();

        assertEquals(4, comment.getPostId());
        assertEquals("writer", comment.getUserLogin());
        assertEquals("Отличная статья, спасибо!", comment.getText());
        assertEquals(Timestamp.valueOf("2022-01-03 18:40:00"), comment.getPublishedAt());
    }

    @Test
    void testFindersSelectByPostAndByLogin() throws Exception {
        this.comments.add(comment(1, "writer", "Second on post 1"));

        assertEquals(Arrays.asList("Cool", "Second on post 1"), texts(this.comments.getByPostId(1)));
        assertEquals(2, this.comments.getByUserLogin("Andrey2008").size());
        assertEquals(Arrays.asList("Second on post 1"), texts(this.comments.getByPostIdAndUserLogin(1, "writer")));
        assertTrue(this.comments.getByPostId(2).isEmpty());
        assertTrue(this.comments.getByUserLogin("nobody").isEmpty());
    }

    @Test
    void testFindersListCommentsOldestFirstThenById() throws Exception {
        // added after the seed comment "Cool" (2014) but dated earlier, and two of the same second
        PostCommentEntity earlier = comment(1, "writer", "earlier");
        earlier.setPublishedAt(Timestamp.valueOf("2010-01-01 00:00:00"));
        this.comments.add(earlier);
        this.comments.add(comment(1, "alexey", "same second, first"));
        this.comments.add(comment(1, "alexey", "same second, second"));
        this.comments.add(comment(3, "Andrey2008", "older on post 3"));
        PostCommentEntity old = this.comments.getByUserLogin("Andrey2008").get(2);
        old.setPublishedAt(Timestamp.valueOf("2001-01-01 00:00:00"));
        this.comments.update(old);

        assertEquals(Arrays.asList("earlier", "Cool", "same second, first", "same second, second"),
                texts(this.comments.getByPostId(1)));
        assertEquals(Arrays.asList("same second, first", "same second, second"),
                texts(this.comments.getByPostIdAndUserLogin(1, "alexey")));
        assertEquals(Arrays.asList("older on post 3", "Cool", "Thanks, the dual-boot part was exactly what I needed."),
                texts(this.comments.getByUserLogin("Andrey2008")));
    }

    @Test
    void testAddAllowsSeveralCommentsByOneUser() throws Exception {
        long first = this.comments.add(comment(2, "alexey", "first"));
        long second = this.comments.add(comment(2, "alexey", "second"));

        assertEquals(Arrays.asList("first", "second"), texts(this.comments.getByPostIdAndUserLogin(2, "alexey")));
        assertTrue(second > first);
    }

    @Test
    void testAddOnUnknownPostIsRefused() {
        assertThrows(RepositoryException.class, () -> this.comments.add(comment(999, "alexey", "orphan")));
    }

    @Test
    void testUpdateOfTheLoadedCommentChangesItsText() throws Exception {
        PostCommentEntity comment = this.comments.find(1).get();
        comment.setText("Very cool");

        this.comments.update(comment);

        PostCommentEntity stored = this.comments.find(1).get();
        assertEquals("Very cool", stored.getText());
        assertEquals(1, stored.getPostId());
        assertEquals("Andrey2008", stored.getUserLogin());
    }

    @Test
    void testRemoveDeletesThatCommentOnly() throws Exception {
        this.comments.removeById(1);

        assertFalse(this.comments.find(1).isPresent());
        assertEquals(2, this.comments.getAll().size());
    }

    @Test
    void testRemoveByPostIdDeletesThatPostsCommentsOnly() throws Exception {
        this.comments.add(comment(1, "writer", "Second on post 1"));

        this.comments.removeByPostId(1);

        assertTrue(this.comments.getByPostId(1).isEmpty());
        assertEquals(2, this.comments.getAll().size());
    }

    @Test
    void testUpdateUserLoginRenamesTheAuthorOfEveryComment() throws Exception {
        this.comments.updateUserLogin("Andrey2008", "Andrey");

        assertEquals(2, this.comments.getByUserLogin("Andrey").size());
        assertTrue(this.comments.getByUserLogin("Andrey2008").isEmpty());
        assertEquals("writer", this.comments.find(3).get().getUserLogin());
    }

}
