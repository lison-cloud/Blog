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
import by.bsuir.blog.entities.QueuedCommentRow;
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

    /** An approved comment to add */
    private static PostCommentEntity comment(long postId, long userId, String text) {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setPostId(postId);
        comment.setUserId(userId);
        comment.setText(text);
        comment.setPublishedAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        comment.setApproved(true);
        return comment;
    }

    /** A comment to add that waits for an admin's approval */
    private static PostCommentEntity waiting(long postId, long userId, String text, String publishedAt) {
        PostCommentEntity comment = comment(postId, userId, text);
        comment.setApproved(false);
        comment.setPublishedAt(Timestamp.valueOf(publishedAt));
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
    void testCountByPostIdsLeavesOutWaitingComments() throws Exception {
        this.comments.add(waiting(3, ALEXEY, "waiting on 3", "2026-11-21 10:00:00"));
        this.comments.add(waiting(2, ALEXEY, "waiting on 2", "2026-11-21 10:00:00"));

        Map<Long, Long> byPost = this.comments.countByPostIds(Arrays.asList(1L, 2L, 3L, 4L)).stream()
                .collect(Collectors.toMap(CommentCountRow::getPostId, CommentCountRow::getTotal));

        assertEquals(Long.valueOf(1), byPost.get(3L));
        assertFalse(byPost.containsKey(2L), "only a waiting comment: no row");
        // the finders still read them, for their author and admins
        assertEquals(Arrays.asList("Thanks, the dual-boot part was exactly what I needed.", "waiting on 3"),
                texts(this.comments.getByPostId(3)));
        assertFalse(this.comments.getByPostId(3).get(1).isApproved());
    }

    @Test
    void testTheSeededCommentsAreApproved() throws Exception {
        for (PostCommentEntity comment : this.comments.getAll()) {
            assertTrue(comment.isApproved(), comment.getText());
        }
        assertEquals(0, this.comments.countWaiting());
    }

    @Test
    void testHasApprovedTellsAKnownMemberInOneStatement() throws Exception {
        this.comments.add(waiting(1, ALEXEY, "waiting", "2026-11-21 10:00:00"));
        this.db.statements();

        assertTrue(this.comments.hasApproved(ANDREY));
        assertEquals(1, this.db.statements());
        assertTrue(this.comments.hasApproved(WRITER));
        assertFalse(this.comments.hasApproved(ALEXEY), "only a waiting comment");
        assertFalse(this.comments.hasApproved(1), "no comment");
    }

    @Test
    void testTheQueueListsWaitingCommentsOldestFirstWithTheirPostInOneStatement() throws Exception {
        this.comments.add(waiting(3, ALEXEY, "newer", "2026-11-22 10:00:00"));
        this.comments.add(waiting(1, ALEXEY, "older", "2026-11-21 10:00:00"));
        this.comments.add(waiting(4, ANDREY, "same second", "2026-11-22 10:00:00"));
        this.db.statements();

        List<QueuedCommentRow> page = this.comments.getWaitingPage(0, 10);

        assertEquals(1, this.db.statements());
        assertEquals(Arrays.asList("older", "newer", "same second"), texts(page));
        assertEquals("alexey", page.get(0).getUserLogin());
        assertEquals("Расширенный материал по Java 8", page.get(0).getPostTitle());
        assertEquals("228603", page.get(0).getPostSlug());
        assertFalse(page.get(0).isApproved());
        assertEquals(Arrays.asList("newer"), texts(this.comments.getWaitingPage(1, 1)));
        assertEquals(3, this.comments.countWaiting());
    }

    @Test
    void testApprovingAndEditingWriteOnlyTheirColumns() throws Exception {
        long id = this.comments.add(waiting(1, ALEXEY, "first text", "2026-11-21 10:00:00"));

        // the author edits it while an admin approves the copy read before: neither undoes the other
        PostCommentEntity readByTheAdmin = this.comments.find(id).get();
        PostCommentEntity readByTheAuthor = this.comments.find(id).get();
        readByTheAuthor.setText("edited text");
        readByTheAuthor.setUpdatedAt(Timestamp.valueOf("2026-11-21 11:00:00"));
        this.comments.updateText(readByTheAuthor);
        readByTheAdmin.setApproved(true);
        this.comments.updateApproved(readByTheAdmin);

        PostCommentEntity stored = this.comments.find(id).get();
        assertTrue(stored.isApproved());
        assertEquals("edited text", stored.getText());
        assertEquals(Timestamp.valueOf("2026-11-21 11:00:00"), stored.getUpdatedAt());
        assertTrue(this.comments.hasApproved(ALEXEY));
    }

    @Test
    void testCountByNoPostIdsSendsNoStatement() throws Exception {
        this.db.statements();

        assertTrue(this.comments.countByPostIds(new ArrayList<Long>()).isEmpty());
        assertEquals(0, this.db.statements());
    }

}
