package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.entities.CommentCountRow;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostCommentRow;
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

    // the seeded users' ids
    private static final long WRITER = 2;
    private static final long ALEXEY = 3;
    private static final long ANDREY = 6;

    private static List<String> texts(List<? extends PostCommentEntity> comments) {
        return comments.stream().map(PostCommentEntity::getText).collect(Collectors.toList());
    }

    private static PostCommentEntity comment(long postId, long userId, String text) {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setPostId(postId);
        comment.setUserId(userId);
        comment.setText(text);
        comment.setPublishedAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        return comment;
    }

    @Test
    void testFindReadsEveryColumn() throws Exception {
        PostCommentEntity comment = this.comments.find(3).get();

        assertEquals(4, comment.getPostId());
        assertEquals(WRITER, comment.getUserId());
        assertEquals("Отличная статья, спасибо!", comment.getText());
        assertEquals(Timestamp.valueOf("2022-01-03 18:40:00"), comment.getPublishedAt());
    }

    @Test
    void testGetRowReadsTheCommentWithItsAuthorsLogin() throws Exception {
        PostCommentRow row = this.comments.getRow(3).get();

        assertEquals(4, row.getPostId());
        assertEquals(WRITER, row.getUserId());
        assertEquals("writer", row.getUserLogin());
        assertEquals("Отличная статья, спасибо!", row.getText());
        assertFalse(this.comments.getRow(999).isPresent());
    }

    @Test
    void testFindersSelectByPostAndByUserWithTheLogin() throws Exception {
        this.comments.add(comment(1, WRITER, "Second on post 1"));

        assertEquals(Arrays.asList("Cool", "Second on post 1"), texts(this.comments.getByPostId(1)));
        assertEquals(Arrays.asList("Andrey2008", "writer"), this.comments.getByPostId(1).stream()
                .map(PostCommentRow::getUserLogin).collect(Collectors.toList()));
        assertEquals(2, this.comments.getByUserId(ANDREY).size());
        assertEquals("Andrey2008", this.comments.getByUserId(ANDREY).get(0).getUserLogin());
        assertTrue(this.comments.getByPostId(2).isEmpty());
        assertTrue(this.comments.getByUserId(999).isEmpty());
    }

    @Test
    void testRowsShowTheCurrentLoginOfTheAuthor() throws Exception {
        this.db.execute("UPDATE blog.user SET u_login = 'Андрей' WHERE u_id = 6");

        assertEquals("Андрей", this.comments.getRow(1).get().getUserLogin());
        assertEquals(2, this.comments.getByUserId(ANDREY).size());
    }

    @Test
    void testFindersListCommentsOldestFirstThenById() throws Exception {
        // added after the seed comment "Cool" (2014) but dated earlier, and two of the same second
        PostCommentEntity earlier = comment(1, WRITER, "earlier");
        earlier.setPublishedAt(Timestamp.valueOf("2010-01-01 00:00:00"));
        this.comments.add(earlier);
        this.comments.add(comment(1, ALEXEY, "same second, first"));
        this.comments.add(comment(1, ALEXEY, "same second, second"));
        this.comments.add(comment(3, ANDREY, "older on post 3"));
        PostCommentEntity old = this.comments.find(this.comments.getByUserId(ANDREY).get(2).getId()).get();
        old.setPublishedAt(Timestamp.valueOf("2001-01-01 00:00:00"));
        this.comments.update(old);

        assertEquals(Arrays.asList("earlier", "Cool", "same second, first", "same second, second"),
                texts(this.comments.getByPostId(1)));
        assertEquals(Arrays.asList("older on post 3", "Cool", "Thanks, the dual-boot part was exactly what I needed."),
                texts(this.comments.getByUserId(ANDREY)));
    }

    @Test
    void testAddAllowsSeveralCommentsByOneUser() throws Exception {
        long first = this.comments.add(comment(2, ALEXEY, "first"));
        long second = this.comments.add(comment(2, ALEXEY, "second"));

        assertEquals(Arrays.asList("first", "second"), texts(this.comments.getByPostId(2)));
        assertTrue(second > first);
    }

    @Test
    void testAddOnUnknownPostIsRefused() {
        assertThrows(RepositoryException.class, () -> this.comments.add(comment(999, ALEXEY, "orphan")));
    }

    @Test
    void testAddByUnknownUserIsRefused() {
        assertThrows(RepositoryException.class, () -> this.comments.add(comment(1, 999, "nobody's")));
    }

    @Test
    void testUpdateOfTheLoadedCommentChangesItsText() throws Exception {
        PostCommentEntity comment = this.comments.find(1).get();
        comment.setText("Very cool");

        this.comments.update(comment);

        PostCommentEntity stored = this.comments.find(1).get();
        assertEquals("Very cool", stored.getText());
        assertEquals(1, stored.getPostId());
        assertEquals(ANDREY, stored.getUserId());
    }

    @Test
    void testRemoveDeletesThatCommentOnly() throws Exception {
        this.comments.removeById(1);

        assertFalse(this.comments.find(1).isPresent());
        assertEquals(2, this.comments.getAll().size());
    }

    @Test
    void testRemoveByPostIdDeletesThatPostsCommentsOnly() throws Exception {
        this.comments.add(comment(1, WRITER, "Second on post 1"));

        this.comments.removeByPostId(1);

        assertTrue(this.comments.getByPostId(1).isEmpty());
        assertEquals(2, this.comments.getAll().size());
    }


    @Test
    void testCountByPostIdsCountsTheCommentsOfEachPostInOneStatement() throws Exception {
        this.comments.add(comment(3, WRITER, "second on 3"));
        this.comments.add(comment(3, ALEXEY, "third on 3"));
        this.db.statements();

        List<CommentCountRow> counts = this.comments.countByPostIds(Arrays.asList(1L, 2L, 3L, 4L));

        assertEquals(1, this.db.statements());
        Map<Long, Long> byPost = counts.stream()
                .collect(Collectors.toMap(CommentCountRow::getPostId, CommentCountRow::getTotal));
        // post 2 has none, so no row
        assertEquals(3, byPost.size());
        assertEquals(Long.valueOf(1), byPost.get(1L));
        assertEquals(Long.valueOf(3), byPost.get(3L));
        assertEquals(Long.valueOf(1), byPost.get(4L));
    }

    @Test
    void testCountByNoPostIdsSendsNoStatement() throws Exception {
        this.db.statements();

        assertTrue(this.comments.countByPostIds(new ArrayList<Long>()).isEmpty());
        assertEquals(0, this.db.statements());
    }

}
