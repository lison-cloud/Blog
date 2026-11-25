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

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.ValidationException;

class PostServiceImplTest {

    private final FakeCategoryRepository categories = new FakeCategoryRepository();
    private final FakeTagRepository tags = new FakeTagRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(this.categories, this.tags, this.comments);
    private final FakeUserRepository users = new FakeUserRepository();

    private final FakeTransactions transactions = new FakeTransactions();

    private final PostService service = new PostServiceImpl(this.posts, this.users, this.categories, this.tags,
            new PostCommentServiceImpl(this.posts, this.comments), this.transactions);

    private final UserEntity anna = user("anna");
    private final UserEntity boris = user("boris");
    private final Category java = category("Java", "java");
    private final Category life = category("Life", "life");

    private UserEntity user(String login) {
        UserEntity user = new UserEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setPasswordHash("x");
        return this.users.insert(user);
    }

    private Category category(String title, String slug) {
        Category category = new Category();
        category.setTitle(title);
        category.setSlug(slug);
        return this.categories.insert(category);
    }

    /** A stored post; a draft when publishedAt is null */
    private PostEntity post(String slug, UserEntity author, Category category, String createdAt, String publishedAt,
            String... tagTitles) throws Exception {
        PostEntity post = new PostEntity();
        post.setTitle("Title of " + slug);
        post.setSlug(slug);
        post.setContent("Content of " + slug);
        post.setUserId(author.getId());
        post.setCategoryId(category.getId());
        post.setCreatedAt(Timestamp.valueOf(createdAt));
        post.setPublished(publishedAt != null);
        post.setPublishedAt(publishedAt == null ? null : Timestamp.valueOf(publishedAt));
        this.posts.insert(post);
        for (String title : tagTitles) {
            long tagId = this.tags.getByTitle(title).isPresent() ? this.tags.getByTitle(title).get().getId()
                    : this.tags.add(title);
            this.tags.addPostTag(tagId, post.getId());
        }
        return post;
    }

    private PostCommentEntity comment(PostEntity post, UserEntity author, String text) {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setPostId(post.getId());
        comment.setUserLogin(author.getLogin());
        comment.setText(text);
        comment.setPublishedAt(Timestamp.valueOf("2026-05-01 12:00:00"));
        return this.comments.insert(comment);
    }

    private static List<String> slugs(List<Post> posts) {
        return posts.stream().map(Post::getSlug).collect(Collectors.toList());
    }

    /** Posts of both users in both categories, published at different times, plus drafts */
    private void seedFeed() throws Exception {
        post("old", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00", "java");
        post("newest", this.boris, this.java, "2026-03-01 10:00:00", "2026-03-02 10:00:00", "java", "jdbc");
        post("middle", this.anna, this.life, "2026-02-01 10:00:00", "2026-02-02 10:00:00", "jdbc");
        post("anna-draft", this.anna, this.java, "2026-04-01 10:00:00", null, "java");
        post("boris-draft", this.boris, this.life, "2026-01-15 10:00:00", null, "jdbc");
    }

    @Test
    void testSaveStoresPublishedPostWithAuthorCategoryAndTags() throws Exception {
        long existingTag = this.tags.add("java");
        Post post = new Post();
        post.setUserLogin("anna");
        post.setTitle("Connection pools");
        post.setSlug("connection-pools");
        post.setContent("How the pool works");
        post.setCategory(this.java);
        post.setTags(Arrays.asList("java", "jdbc"));
        post.setPublished(true);

        this.service.save(post);

        PostEntity stored = this.posts.getBySlug("connection-pools").get();
        assertEquals(stored.getId(), post.getId());
        assertEquals("Connection pools", stored.getTitle());
        assertEquals(this.anna.getId(), stored.getUserId());
        assertEquals(this.java.getId(), stored.getCategoryId());
        assertTrue(stored.isPublished());
        assertNotNull(stored.getCreatedAt());
        assertNotNull(stored.getPublishedAt());

        // the existing tag is reused, the missing one is created, and both are linked
        assertEquals(2, this.tags.rows().size());
        long newTag = this.tags.getByTitle("jdbc").get().getId();
        assertTrue(this.tags.isLinked(existingTag, stored.getId()));
        assertTrue(this.tags.isLinked(newTag, stored.getId()));
        // the post and its tags in one transaction (PostServiceImplIT shows the rollback on MySQL)
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testSaveRejectsPostWithoutTitleSlugOrCategory() {
        Post noTitle = new Post();
        noTitle.setUserLogin("anna");
        noTitle.setSlug("s");
        noTitle.setCategory(this.java);
        Post noSlug = new Post();
        noSlug.setUserLogin("anna");
        noSlug.setTitle("t");
        noSlug.setCategory(this.java);
        Post noCategory = new Post();
        noCategory.setUserLogin("anna");
        noCategory.setTitle("t");
        noCategory.setSlug("s");

        assertThrows(ValidationException.class, () -> this.service.save(noTitle));
        assertThrows(ValidationException.class, () -> this.service.save(noSlug));
        assertThrows(ValidationException.class, () -> this.service.save(noCategory));
        assertTrue(this.posts.rows().isEmpty());
    }

    @Test
    void testSaveOfFormTagsSkipsTheBlanksTheSplitLeaves() throws Exception {
        Post post = new Post();
        post.setUserLogin("anna");
        post.setTitle("Tags");
        post.setSlug("tags");
        post.setCategory(this.java);
        // "java  jdbc".split("\\s") and an empty field
        post.setTags(Arrays.asList("java", "", "jdbc"));

        this.service.save(post);

        assertEquals(Arrays.asList("java", "jdbc"), this.service.getBySlug("tags").get().getTags());
    }

    @Test
    void testSaveStoresDraftWithoutPublicationDate() throws Exception {
        Post post = new Post();
        post.setUserLogin("anna");
        post.setTitle("Draft");
        post.setSlug("draft");
        post.setContent("Not ready");
        post.setCategory(this.life);
        post.setTags(Arrays.asList());

        this.service.save(post);

        PostEntity stored = this.posts.getBySlug("draft").get();
        assertFalse(stored.isPublished());
        assertNotNull(stored.getCreatedAt());
        assertNull(stored.getPublishedAt());
        assertTrue(this.tags.getByPostId(stored.getId()).isEmpty());
    }

    @Test
    void testSaveRejectsMissingPost() {
        assertThrows(ValidationException.class, () -> this.service.save(null));
        assertTrue(this.posts.rows().isEmpty());
    }

    @Test
    void testGetBySlugGivesPostWithAuthorCategoryTagsAndComments() throws Exception {
        PostEntity stored = post("pools", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00",
                "java", "jdbc");
        comment(stored, this.boris, "first");
        comment(stored, this.anna, "second");

        Post post = this.service.getBySlug("pools").get();

        assertEquals(stored.getId(), post.getId());
        assertEquals("Title of pools", post.getTitle());
        assertEquals("Content of pools", post.getContent());
        assertEquals("anna", post.getUserLogin());
        assertEquals("java", post.getCategory().getSlug());
        assertEquals(Arrays.asList("java", "jdbc"), post.getTags());
        assertTrue(post.isPublished());
        assertEquals(Timestamp.valueOf("2026-01-02 10:00:00"), post.getPublishedAt());
        assertEquals(Arrays.asList("first", "second"),
                post.getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertEquals(Arrays.asList("boris", "anna"),
                post.getComments().stream().map(PostComment::getUserLogin).collect(Collectors.toList()));
    }

    @Test
    void testGetBySlugOfUnknownSlugGivesEmpty() throws Exception {
        seedFeed();

        assertFalse(this.service.getBySlug("no-such-post").isPresent());
    }

    @Test
    void testGetBySlugRejectsMissingSlug() {
        assertThrows(ValidationException.class, () -> this.service.getBySlug(null));
        assertThrows(ValidationException.class, () -> this.service.getBySlug(""));
    }

    @Test
    void testLatestPostsArePublishedOnlyNewestFirst() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("newest", "middle", "old"), slugs(this.service.getLatestPost()));
    }

    @Test
    void testListedPostsCarryAuthorCategoryAndTags() throws Exception {
        seedFeed();

        Post newest = this.service.getLatestPost().get(0);

        assertEquals("boris", newest.getUserLogin());
        assertEquals("java", newest.getCategory().getSlug());
        assertEquals(Arrays.asList("java", "jdbc"), newest.getTags());
    }

    @Test
    void testTagPostsArePublishedOnlyNewestFirst() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("newest", "middle"), slugs(this.service.getTagPost("jdbc")));
        assertEquals(Arrays.asList("newest", "old"), slugs(this.service.getTagPost("java")));
        assertTrue(this.service.getTagPost("no-such-tag").isEmpty());
    }

    @Test
    void testCategoryPostsArePublishedOnlyNewestFirst() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("newest", "old"), slugs(this.service.getCategoryPost("java")));
        assertEquals(Arrays.asList("middle"), slugs(this.service.getCategoryPost("life")));
        assertTrue(this.service.getCategoryPost("no-such-category").isEmpty());
    }

    @Test
    void testUserPostsForTheAuthorIncludeTheirDraftsNewestFirst() throws Exception {
        seedFeed();

        // drafts are ordered by creation date, published posts by publication date
        assertEquals(Arrays.asList("anna-draft", "middle", "old"), slugs(this.service.getUserPost("anna")));
        assertEquals(Arrays.asList("newest", "boris-draft"), slugs(this.service.getUserPost("boris")));
    }

    @Test
    void testPublishedUserPostsForOtherReadersLeaveOutDrafts() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("middle", "old"), slugs(this.service.getPublishedUserPost("anna")));
        assertEquals(Arrays.asList("newest"), slugs(this.service.getPublishedUserPost("boris")));
    }

    @Test
    void testNoListShowsADraftToAnyoneButItsAuthor() throws Exception {
        seedFeed();

        for (List<Post> list : Arrays.asList(this.service.getLatestPost(), this.service.getTagPost("java"),
                this.service.getTagPost("jdbc"), this.service.getCategoryPost("java"),
                this.service.getCategoryPost("life"), this.service.getPublishedUserPost("anna"),
                this.service.getPublishedUserPost("boris"))) {
            assertTrue(list.stream().allMatch(Post::isPublished), slugs(list).toString());
        }
    }

    @Test
    void testPostsWithUserCommentHoldOnlyThatUsersComments() throws Exception {
        PostEntity first = post("first", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00");
        PostEntity second = post("second", this.anna, this.java, "2026-02-01 10:00:00", "2026-02-02 10:00:00");
        post("uncommented", this.anna, this.java, "2026-03-01 10:00:00", "2026-03-02 10:00:00");
        comment(first, this.anna, "by anna");
        comment(first, this.boris, "by boris on first");
        comment(second, this.boris, "by boris on second");

        List<Post> commented = this.service.getWithUserComment("boris");

        assertEquals(Arrays.asList("first", "second"), slugs(commented));
        assertEquals(Arrays.asList("by boris on first"),
                commented.get(0).getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertEquals(Arrays.asList("by boris on second"),
                commented.get(1).getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertTrue(this.service.getWithUserComment("nobody").isEmpty());
    }

}
