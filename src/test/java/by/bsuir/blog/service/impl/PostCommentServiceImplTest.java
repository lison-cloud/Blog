package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.ValidationException;

class PostCommentServiceImplTest {

    private final FakeUserRepository users = new FakeUserRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(this.users, new FakeCategoryRepository(),
            new FakeTagRepository(), this.comments);
    private final UserEntity anna = user("anna");
    private final UserEntity boris = user("boris");

    private final PostCommentService service = new PostCommentServiceImpl(this.comments);

    private final PostEntity pools = post("pools");
    private final PostEntity drafts = post("drafts");

    private PostEntity post(String slug) {
        PostEntity post = new PostEntity();
        post.setSlug(slug);
        post.setTitle(slug);
        post.setPublished(true);
        return this.posts.insert(post);
    }

    private UserEntity user(String login) {
        UserEntity user = new UserEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        return this.users.insert(user);
    }

    /** A comment as SendCommentAction makes it: the author by id */
    private PostComment comment(String login, String text) {
        PostComment comment = new PostComment();
        comment.setUserId("anna".equals(login) ? this.anna.getId() : this.boris.getId());
        comment.setText(text);
        return comment;
    }

    private static List<String> texts(List<PostComment> comments) {
        return comments.stream().map(PostComment::getText).collect(Collectors.toList());
    }

    @Test
    void testSaveStoresCommentOnThatPostWithADate() throws Exception {
        this.service.save(comment("anna", "Nice post"), this.pools.getId(), true);

        PostCommentEntity stored = this.comments.rows().get(0);
        assertEquals(this.pools.getId(), stored.getPostId());
        assertEquals(this.anna.getId(), stored.getUserId());
        assertEquals("Nice post", stored.getText());
        assertNotNull(stored.getPublishedAt());
    }

    @Test
    void testSaveByIdStoresCommentOnThatPost() throws Exception {
        this.service.save(comment("anna", "Nice post"), this.drafts.getId(), true);

        assertEquals(this.drafts.getId(), this.comments.rows().get(0).getPostId());
    }

    @Test
    void testUserMayCommentMoreThanOnce() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId(), true);
        this.service.save(comment("anna", "second"), this.pools.getId(), true);
        this.service.save(comment("anna", "elsewhere"), this.drafts.getId(), true);

        assertEquals(3, this.comments.rows().size());
    }

    @Test
    void testSaveRejectsInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.save(null, this.pools.getId(), true));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", "x"), 0, true));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", " \n"), this.pools.getId(), true));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", null), this.pools.getId(), true));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", ""), this.drafts.getId(), true));
        PostComment anonymous = comment("anna", "no author");
        anonymous.setUserId(0);
        assertThrows(ValidationException.class, () -> this.service.save(anonymous, this.pools.getId(), true));
        assertTrue(this.comments.rows().isEmpty());
    }

    @Test
    void testPostCommentsAreThatPostsInOrder() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId(), true);
        this.service.save(comment("boris", "other post"), this.drafts.getId(), true);
        this.service.save(comment("boris", "second"), this.pools.getId(), true);

        List<PostComment> comments = this.service.getPostComment(this.pools.getId());

        assertEquals(Arrays.asList("first", "second"), texts(comments));
        assertEquals("boris", comments.get(1).getUserLogin());
        assertEquals(this.boris.getId(), comments.get(1).getUserId());
        assertNotNull(comments.get(1).getPublishedAt());
        assertTrue(this.service.getPostComment(999).isEmpty());
    }

    @Test
    void testLookupsRejectInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.getPostComment(0));
    }

    @Test
    void testDeleteRemovesOnlyThatComment() throws Exception {
        this.service.save(comment("anna", "kept"), this.pools.getId(), true);
        this.service.save(comment("anna", "deleted"), this.pools.getId(), true);
        long deleted = this.comments.rows().get(1).getId();

        this.service.delete(deleted);

        assertEquals(Arrays.asList("kept"), texts(this.service.getPostComment(this.pools.getId())));
        assertFalse(this.comments.find(deleted).isPresent());
        assertThrows(ValidationException.class, () -> this.service.delete(0));
    }

    @Test
    void testCommentDateIsTheTimeOfSaving() throws Exception {
        Timestamp before = new Timestamp(System.currentTimeMillis());
        this.service.save(comment("anna", "now"), this.pools.getId(), true);
        Timestamp after = new Timestamp(System.currentTimeMillis());

        Timestamp saved = this.comments.rows().get(0).getPublishedAt();
        assertFalse(saved.before(before));
        assertFalse(saved.after(after));
    }

    @Test
    void testUpdateReplacesTheTextOnlyAndDatesTheChange() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId(), true);
        PostCommentEntity stored = this.comments.rows().get(0);
        Timestamp published = stored.getPublishedAt();

        assertTrue(this.service.update(stored.getId(), "second"));

        assertEquals("second", stored.getText());
        assertNotNull(stored.getUpdatedAt());
        assertEquals(0, stored.getUpdatedAt().getNanos(), "whole seconds");
        assertEquals(published, stored.getPublishedAt());
        assertEquals(this.anna.getId(), stored.getUserId());
        assertEquals(this.pools.getId(), stored.getPostId());
        PostComment shown = this.service.getById(stored.getId()).get();
        assertEquals(stored.getUpdatedAt(), shown.getUpdatedAt());
        assertEquals(this.pools.getId(), shown.getPostId());
    }

    @Test
    void testUpdateRefusesABlankTextAndSaysWhenThereIsNoComment() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId(), true);
        long id = this.comments.rows().get(0).getId();

        assertThrows(ValidationException.class, () -> this.service.update(id, " \n "));
        assertThrows(ValidationException.class, () -> this.service.update(id, null));
        assertEquals("first", this.comments.rows().get(0).getText());
        assertNull(this.comments.rows().get(0).getUpdatedAt());
        assertFalse(this.service.update(999, "text"));
    }


    // moderation of new members (decision 11)

    @Test
    void testAMembersFirstCommentWaitsAndATrustedAuthorsDoesNot() throws Exception {
        assertTrue(this.service.save(comment("anna", "first"), this.pools.getId(), false));
        assertFalse(this.comments.rows().get(0).isApproved());
        assertEquals(1, this.comments.approvedQueries, "one query decides it");

        // a writer or an admin: approved at once, also their first comment, without the query
        assertFalse(this.service.save(comment("boris", "by a writer"), this.pools.getId(), true));
        assertTrue(this.comments.rows().get(1).isApproved());
        assertEquals(1, this.comments.approvedQueries);

        // anna still has no approved comment: her second one waits too
        assertTrue(this.service.save(comment("anna", "second"), this.pools.getId(), false));
        assertFalse(this.comments.rows().get(2).isApproved());
    }

    @Test
    void testApprovingAMembersCommentLetsTheirLaterCommentsAppearAtOnce() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId(), false);
        this.service.save(comment("anna", "second, sent before the approval"), this.drafts.getId(), false);
        long first = this.comments.rows().get(0).getId();

        PostComment approved = this.service.approve(first).get();

        assertEquals("anna", approved.getUserLogin());
        assertTrue(approved.isApproved());
        assertTrue(this.comments.find(first).get().isApproved());
        // the other waiting comment keeps waiting for the admin's decision
        assertFalse(this.comments.rows().get(1).isApproved());
        // the next one appears at once
        assertFalse(this.service.save(comment("anna", "third"), this.pools.getId(), false));
        assertTrue(this.comments.rows().get(2).isApproved());
        // boris is still unknown
        assertTrue(this.service.save(comment("boris", "hello"), this.pools.getId(), false));
    }

    @Test
    void testOnlyAWaitingCommentIsApprovedOrDeletedFromTheQueue() throws Exception {
        this.service.save(comment("boris", "approved"), this.pools.getId(), true);
        this.service.save(comment("anna", "waiting"), this.pools.getId(), false);
        long approved = this.comments.rows().get(0).getId();
        long waiting = this.comments.rows().get(1).getId();

        assertFalse(this.service.approve(approved).isPresent(), "not waiting");
        assertFalse(this.service.deleteWaiting(approved).isPresent(), "not waiting");
        assertTrue(this.comments.find(approved).isPresent());
        assertFalse(this.service.approve(999).isPresent());
        assertFalse(this.service.deleteWaiting(999).isPresent());

        assertEquals("waiting", this.service.deleteWaiting(waiting).get().getText());
        assertFalse(this.comments.find(waiting).isPresent());
        assertFalse(this.service.approve(waiting).isPresent(), "deleted meanwhile");
        assertThrows(ValidationException.class, () -> this.service.approve(0));
        assertThrows(ValidationException.class, () -> this.service.deleteWaiting(0));
    }

    @Test
    void testTheQueueListsTheWaitingCommentsOldestFirstWithTheirPost() throws Exception {
        for (int i = 1; i <= 12; i++) {
            this.service.save(comment(i % 2 == 0 ? "anna" : "boris", "waiting " + i), this.pools.getId(), false);
            this.comments.rows().get(i - 1).setPublishedAt(Timestamp.valueOf("2026-05-01 12:00:" + (10 + i)));
        }
        this.service.save(comment("boris", "by a writer"), this.drafts.getId(), true);

        Page<PostComment> first = this.service.getWaiting(1).get();
        assertEquals(12, first.getTotal());
        assertEquals(Page.SIZE, first.getItems().size());
        assertEquals("waiting 1", first.getItems().get(0).getText());
        assertEquals("pools", first.getItems().get(0).getPostSlug());
        assertEquals("pools", first.getItems().get(0).getPostTitle());
        assertEquals("boris", first.getItems().get(0).getUserLogin());
        assertFalse(first.getItems().get(0).isApproved());
        assertEquals(Arrays.asList("waiting 11", "waiting 12"), texts(this.service.getWaiting(2).get().getItems()));
        assertFalse(this.service.getWaiting(3).isPresent());
        assertFalse(this.service.getWaiting(0).isPresent());

        this.comments.rows().forEach(c -> c.setApproved(true));
        assertTrue(this.service.getWaiting(1).get().getItems().isEmpty(), "page 1 always exists");
    }

    @Test
    void testEditingKeepsTheApproval() throws Exception {
        this.service.save(comment("anna", "waiting"), this.pools.getId(), false);
        this.service.save(comment("boris", "approved"), this.pools.getId(), true);

        this.service.update(this.comments.rows().get(0).getId(), "still waiting");
        this.service.update(this.comments.rows().get(1).getId(), "edited after its approval");

        assertFalse(this.comments.rows().get(0).isApproved());
        assertTrue(this.comments.rows().get(1).isApproved(), "an edit does not send it back to the queue");
        assertFalse(this.service.getById(this.comments.rows().get(0).getId()).get().isApproved());
    }

    @Test
    void testCommentsOfAPostIncludeTheWaitingOnesMarked() throws Exception {
        this.service.save(comment("anna", "waiting"), this.pools.getId(), false);
        this.service.save(comment("boris", "approved"), this.pools.getId(), true);

        List<PostComment> all = this.service.getPostComment(this.pools.getId());

        assertEquals(Arrays.asList("waiting", "approved"), texts(all));
        assertFalse(all.get(0).isApproved());
        assertTrue(all.get(1).isApproved());
    }

}
