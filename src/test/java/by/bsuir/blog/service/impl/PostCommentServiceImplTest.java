package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;

class PostCommentServiceImplTest {

    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(new FakeUserRepository(), new FakeCategoryRepository(),
            new FakeTagRepository(), this.comments);

    private final PostCommentService service = new PostCommentServiceImpl(this.posts, this.comments);

    private final PostEntity pools = post("pools");
    private final PostEntity drafts = post("drafts");

    private PostEntity post(String slug) {
        PostEntity post = new PostEntity();
        post.setSlug(slug);
        post.setTitle(slug);
        post.setPublished(true);
        return this.posts.insert(post);
    }

    private static PostComment comment(String login, String text) {
        PostComment comment = new PostComment();
        comment.setUserLogin(login);
        comment.setText(text);
        return comment;
    }

    private static List<String> texts(List<PostComment> comments) {
        return comments.stream().map(PostComment::getText).collect(Collectors.toList());
    }

    @Test
    void testSaveBySlugStoresCommentOnThatPostWithADate() throws Exception {
        this.service.save(comment("anna", "Nice post"), "pools");

        PostCommentEntity stored = this.comments.rows().get(0);
        assertEquals(this.pools.getId(), stored.getPostId());
        assertEquals("anna", stored.getUserLogin());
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
        this.service.save(comment("anna", "first"), "pools");
        this.service.save(comment("anna", "second"), "pools");
        this.service.save(comment("anna", "elsewhere"), "drafts");

        assertEquals(3, this.comments.rows().size());
    }

    @Test
    void testSaveOnUnknownPostSlugStoresNothingAndSaysSo() throws Exception {
        assertFalse(this.service.save(comment("anna", "Nice post"), "no-such-post"));
        assertTrue(this.comments.rows().isEmpty());
        assertTrue(this.service.save(comment("anna", "Nice post"), "pools"));
    }

    @Test
    void testSaveRejectsInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.save(null, "pools"));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", "x"), ""));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", "x"), 0));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", " \n"), "pools"));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", null), "pools"));
        assertThrows(ValidationException.class, () -> this.service.save(comment("anna", ""), this.drafts.getId()));
        assertTrue(this.comments.rows().isEmpty());
    }

    @Test
    void testPostCommentsAreThatPostsInOrder() throws Exception {
        this.service.save(comment("anna", "first"), "pools");
        this.service.save(comment("boris", "other post"), "drafts");
        this.service.save(comment("boris", "second"), "pools");

        List<PostComment> comments = this.service.getPostComment(this.pools.getId());

        assertEquals(Arrays.asList("first", "second"), texts(comments));
        assertEquals("boris", comments.get(1).getUserLogin());
        assertNotNull(comments.get(1).getPublishedAt());
        assertTrue(this.service.getPostComment(999).isEmpty());
    }

    @Test
    void testPostUserCommentsAreThatUsersOnThatPost() throws Exception {
        this.service.save(comment("anna", "first"), "pools");
        this.service.save(comment("boris", "by boris"), "pools");
        this.service.save(comment("anna", "elsewhere"), "drafts");
        this.service.save(comment("anna", "second"), "pools");

        assertEquals(Arrays.asList("first", "second"),
                texts(this.service.getPostUserComment(this.pools.getId(), "anna")));
        assertTrue(this.service.getPostUserComment(this.drafts.getId(), "boris").isEmpty());
    }

    @Test
    void testLookupsRejectInvalidInput() {
        assertThrows(ValidationException.class, () -> this.service.getPostComment(0));
        assertThrows(ValidationException.class, () -> this.service.getPostUserComment(0, "anna"));
        assertThrows(ValidationException.class, () -> this.service.getPostUserComment(1, null));
    }

    @Test
    void testDeleteRemovesOnlyThatComment() throws Exception {
        this.service.save(comment("anna", "kept"), "pools");
        this.service.save(comment("anna", "deleted"), "pools");
        long deleted = this.comments.rows().get(1).getId();

        this.service.delete(deleted);

        assertEquals(Arrays.asList("kept"), texts(this.service.getPostComment(this.pools.getId())));
        assertFalse(this.comments.find(deleted).isPresent());
        assertThrows(ValidationException.class, () -> this.service.delete(0));
    }

    @Test
    void testCommentDateIsTheTimeOfSaving() throws Exception {
        Timestamp before = new Timestamp(System.currentTimeMillis());
        this.service.save(comment("anna", "now"), "pools");
        Timestamp after = new Timestamp(System.currentTimeMillis());

        Timestamp saved = this.comments.rows().get(0).getPublishedAt();
        assertFalse(saved.before(before));
        assertFalse(saved.after(after));
    }

    @Test
    void testUpdateChangesTheTextOnlyAndKeepsPostAuthorAndDate() throws Exception {
        this.service.save(comment("anna", "Nice post"), "pools");
        PostCommentEntity stored = this.comments.rows().get(0);
        Timestamp date = stored.getPublishedAt();
        // as an edit form sends it: id and text, nothing else
        PostComment edited = new PostComment();
        edited.setId(stored.getId());
        edited.setText("Very nice post");

        this.service.update(edited);

        PostCommentEntity updated = this.comments.find(stored.getId()).get();
        assertEquals("Very nice post", updated.getText());
        // review D1: the post id used to be written as 0
        assertEquals(this.pools.getId(), updated.getPostId());
        assertEquals("anna", updated.getUserLogin());
        assertEquals(date, updated.getPublishedAt());
        assertEquals(1, this.comments.rows().size());
    }

    @Test
    void testUpdateOfUnknownCommentFails() {
        PostComment edited = comment("anna", "text");
        edited.setId(999);

        assertThrows(PostCommentServiceException.class, () -> this.service.update(edited));
    }

    @Test
    void testUpdateRejectsInvalidInput() throws Exception {
        this.service.save(comment("anna", "Nice post"), "pools");
        PostComment noId = comment("anna", "text");
        PostComment noText = comment("anna", "");
        noText.setId(this.comments.rows().get(0).getId());

        assertThrows(ValidationException.class, () -> this.service.update(null));
        assertThrows(ValidationException.class, () -> this.service.update(noId));
        assertThrows(ValidationException.class, () -> this.service.update(noText));
        assertEquals("Nice post", this.comments.rows().get(0).getText());
    }

}
