package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.exception.RepositoryException;

/**
 * {@link PostRepositoryImpl} on MySQL. The seed has four published posts, one per author:
 * 1 (writer, develop, 2014), 2 (alexey, develop, 2021-01), 3 (fushiguro, admin, 2021-12) and
 * 4 (designer, design, 2022), with tags and comments.
 */
class PostRepositoryImplIT {

    private IntegrationDatabase db;
    private PostRepository posts;
    private TagRepository tags;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.posts = new PostRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.tags = new TagRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private static List<Long> ids(List<PostEntity> posts) {
        return posts.stream().map(PostEntity::getId).collect(Collectors.toList());
    }

    /** A post by writer (user 2) in category develop (1) */
    private static PostEntity post(String slug, boolean published, String createdAt, String publishedAt) {
        PostEntity post = new PostEntity();
        post.setUserId(2);
        post.setCategoryId(1);
        post.setTitle("Title of " + slug);
        post.setSlug(slug);
        post.setContent("Content of " + slug);
        post.setPublished(published);
        post.setCreatedAt(Timestamp.valueOf(createdAt));
        post.setPublishedAt(publishedAt == null ? null : Timestamp.valueOf(publishedAt));
        return post;
    }

    @Test
    void testGetBySlugReadsEveryColumn() throws Exception {
        PostEntity post = this.posts.getBySlug("599503").get();

        assertEquals(2, post.getId());
        assertEquals(3, post.getUserId());
        assertEquals(1, post.getCategoryId());
        assertEquals("The most interesting C# / .NET blogs and websites", post.getTitle());
        assertTrue(post.getContent().startsWith("Let's take a look"));
        assertTrue(post.isPublished());
        assertEquals(Timestamp.valueOf("2021-01-06 14:00:00"), post.getCreatedAt());
        assertEquals(Timestamp.valueOf("2021-01-07 14:00:00"), post.getPublishedAt());
        assertNull(post.getUpdatedAt());
    }

    @Test
    void testGetBySlugKeepsCyrillicText() throws Exception {
        assertEquals("Расширенный материал по Java 8", this.posts.getBySlug("228603").get().getTitle());
    }

    @Test
    void testGetBySlugAndTitleOfUnknownPostGiveEmpty() throws Exception {
        assertFalse(this.posts.getBySlug("no-such-post").isPresent());
        assertFalse(this.posts.getByTitle("No such post").isPresent());
    }

    @Test
    void testGetByTitleFindsPost() throws Exception {
        assertEquals(4, this.posts.getByTitle("Японский дизайн — больше, чем минимализм").get().getId());
    }

    @Test
    void testLatestPostsArePublishedOnlyNewestFirst() throws Exception {
        this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));

        assertEquals(Arrays.asList(4L, 3L, 2L, 1L), ids(this.posts.getLatestPost()));
    }

    @Test
    void testGetByTagListsThePublishedPostsWithThatTag() throws Exception {
        long draft = this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));
        long linux = this.tags.getByTitle("Linux").get().getId();
        this.tags.addPostTag(linux, draft);

        assertEquals(Arrays.asList(3L), ids(this.posts.getByTag("Linux")));
        assertEquals(Arrays.asList(2L), ids(this.posts.getByTag(".NET")));
        assertTrue(this.posts.getByTag("No such tag").isEmpty());
    }

    @Test
    void testGetByCategorySlugListsPublishedPostsNewestFirst() throws Exception {
        this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));

        assertEquals(Arrays.asList(2L, 1L), ids(this.posts.getByCategorySlug("develop")));
        assertEquals(Arrays.asList(4L), ids(this.posts.getByCategorySlug("design")));
        assertTrue(this.posts.getByCategorySlug("no-such-category").isEmpty());
    }

    @Test
    void testGetByUserIdIncludesDraftsAndGetPublishedByUserIdDoesNot() throws Exception {
        long draft = this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));
        long newer = this.posts.add(post("newer", true, "2026-10-01 10:00:00", "2026-10-02 10:00:00"));

        assertEquals(Arrays.asList(draft, newer, 1L), ids(this.posts.getByUserId(2)));
        assertEquals(Arrays.asList(newer, 1L), ids(this.posts.getPublishedByUserId(2)));
        assertTrue(this.posts.getByUserId(6).isEmpty());
    }

    @Test
    void testGetPostWithUserCommentListsEachCommentedPostOnceNewestFirst() throws Exception {
        PostCommentEntity again = new PostCommentEntity();
        again.setPostId(1);
        again.setUserLogin("Andrey2008");
        again.setText("Still cool");
        again.setPublishedAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()).add(again);

        assertEquals(Arrays.asList(3L, 1L), ids(this.posts.getPostWithUserComment("Andrey2008")));
        assertEquals(Arrays.asList(4L), ids(this.posts.getPostWithUserComment("writer")));
        assertTrue(this.posts.getPostWithUserComment("alexey").isEmpty());
    }

    @Test
    void testAddStoresDraftWithoutPublicationDate() throws Exception {
        long id = this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));

        assertNotEquals(0, id);
        PostEntity stored = this.posts.find(id).get();
        assertEquals("draft", stored.getSlug());
        assertFalse(stored.isPublished());
        assertNull(stored.getPublishedAt());
        assertEquals(Timestamp.valueOf("2026-11-01 10:00:00"), stored.getCreatedAt());
    }

    @Test
    void testAddRejectsTakenSlugAndTitle() {
        assertThrows(RepositoryException.class,
                () -> this.posts.add(post("599503", false, "2026-11-01 10:00:00", null)));
        PostEntity sameTitle = post("other", false, "2026-11-01 10:00:00", null);
        sameTitle.setTitle("The most interesting C# / .NET blogs and websites");
        assertThrows(RepositoryException.class, () -> this.posts.add(sameTitle));
    }

    @Test
    void testUpdateChangesTheLoadedPost() throws Exception {
        PostEntity post = this.posts.find(2).get();
        post.setTitle("Renamed");
        post.setUpdatedAt(Timestamp.valueOf("2026-11-20 10:00:00"));

        this.posts.update(post);

        PostEntity stored = this.posts.find(2).get();
        assertEquals("Renamed", stored.getTitle());
        assertEquals(Timestamp.valueOf("2026-11-20 10:00:00"), stored.getUpdatedAt());
        assertEquals(Timestamp.valueOf("2021-01-06 14:00:00"), stored.getCreatedAt());
        assertEquals(3, stored.getUserId());
    }

    @Test
    void testRemoveDeletesPostWithoutCommentsOrTags() throws Exception {
        long id = this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));

        this.posts.removeById(id);

        assertFalse(this.posts.find(id).isPresent());
        assertEquals(4, this.posts.getAll().size());
    }

}
