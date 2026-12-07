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
        this.service.save(comment("anna", "Nice post"), this.pools.getId());

        PostCommentEntity stored = this.comments.rows().get(0);
        assertEquals(this.pools.getId(), stored.getPostId());
        assertEquals(this.anna.getId(), stored.getUserId());
        assertEquals("Nice post", stored.getText());
        assertNotNull(stored.getPublishedAt());
    }

    @Test
    void testSaveByIdStoresCommentOnThatPost() throws Exception {
        this.service.save(comment("anna", "Nice post"), this.drafts.getId());

        assertEquals(this.drafts.getId(), this.comments.rows().get(0).getPostId());
    }

    @Test
    void testUserMayCommentMoreThanOnce() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId());
        this.service.save(comment("anna", "second"), this.pools.getId());
        this.service.save(comment("anna", "elsewhere"), this.drafts.getId());

        assertEquals(3, this.comments.rows().size());
    }

    @Test
    void testSaveRejectsInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.save(null, this.pools.getId()));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", "x"), 0));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", " \n"), this.pools.getId()));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", null), this.pools.getId()));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", ""), this.drafts.getId()));
        PostComment anonymous = comment("anna", "no author");
        anonymous.setUserId(0);
        assertThrows(ValidationException.class, () -> this.service.save(anonymous, this.pools.getId()));
        assertTrue(this.comments.rows().isEmpty());
    }

    @Test
    void testPostCommentsAreThatPostsInOrder() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId());
        this.service.save(comment("boris", "other post"), this.drafts.getId());
        this.service.save(comment("boris", "second"), this.pools.getId());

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
        this.service.save(comment("anna", "kept"), this.pools.getId());
        this.service.save(comment("anna", "deleted"), this.pools.getId());
        long deleted = this.comments.rows().get(1).getId();

        this.service.delete(deleted);

        assertEquals(Arrays.asList("kept"), texts(this.service.getPostComment(this.pools.getId())));
        assertFalse(this.comments.find(deleted).isPresent());
        assertThrows(ValidationException.class, () -> this.service.delete(0));
    }

    @Test
    void testCommentDateIsTheTimeOfSaving() throws Exception {
        Timestamp before = new Timestamp(System.currentTimeMillis());
        this.service.save(comment("anna", "now"), this.pools.getId());
        Timestamp after = new Timestamp(System.currentTimeMillis());

        Timestamp saved = this.comments.rows().get(0).getPublishedAt();
        assertFalse(saved.before(before));
        assertFalse(saved.after(after));
    }

    @Test
    void testUpdateReplacesTheTextOnlyAndDatesTheChange() throws Exception {
        this.service.save(comment("anna", "first"), this.pools.getId());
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
        this.service.save(comment("anna", "first"), this.pools.getId());
        long id = this.comments.rows().get(0).getId();

        assertThrows(ValidationException.class, () -> this.service.update(id, " \n "));
        assertThrows(ValidationException.class, () -> this.service.update(id, null));
        assertEquals("first", this.comments.rows().get(0).getText());
        assertNull(this.comments.rows().get(0).getUpdatedAt());
        assertFalse(this.service.update(999, "text"));
    }

}
