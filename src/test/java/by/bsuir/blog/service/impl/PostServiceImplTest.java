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
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

class PostServiceImplTest {

    private final FakeCategoryRepository categories = new FakeCategoryRepository();
    private final FakeTagRepository tags = new FakeTagRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(this.categories, this.tags, this.comments);
    private final FakeUserRepository users = new FakeUserRepository();

    private final FakeTransactions transactions = new FakeTransactions();

    private final PostService service = new PostServiceImpl(this.posts, this.users, this.categories, this.tags,
            this.comments, new PostCommentServiceImpl(this.posts, this.comments), this.transactions);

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
    void testSaveRejectsPostWithoutTitleOrCategory() {
        Post noTitle = new Post();
        noTitle.setUserLogin("anna");
        noTitle.setSlug("s");
        noTitle.setCategory(this.java);
        Post noCategory = new Post();
        noCategory.setUserLogin("anna");
        noCategory.setTitle("t");

        assertThrows(ValidationException.class, () -> this.service.save(noTitle));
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

    private Post titled(String title) {
        Post post = new Post();
        post.setUserLogin("anna");
        post.setTitle(title);
        post.setCategory(this.java);
        return post;
    }

    @Test
    void testSaveMakesTheSlugFromTheTitleAndIgnoresAGivenOne() throws Exception {
        Post post = titled("Пулы соединений в Java");
        post.setSlug("my-own");

        this.service.save(post);

        assertEquals("puly-soedineniy-v-java", post.getSlug());
        assertEquals(post.getId(), this.posts.getBySlug("puly-soedineniy-v-java").get().getId());
        assertFalse(this.posts.getBySlug("my-own").isPresent());
    }

    @Test
    void testSaveNumbersATakenSlug() throws Exception {
        Post first = titled("Connection pools");
        Post second = titled("Connection pools!");
        Post third = titled("Connection: pools");

        this.service.save(first);
        this.service.save(second);
        this.service.save(third);

        assertEquals("connection-pools", first.getSlug());
        assertEquals("connection-pools-2", second.getSlug());
        assertEquals("connection-pools-3", third.getSlug());
        assertEquals(3, this.posts.rows().size());
    }

    @Test
    void testSaveRefusesATakenTitleWhateverItsCase() throws Exception {
        this.service.save(titled("Connection pools"));

        assertThrows(TitleTakenException.class, () -> this.service.save(titled("Connection pools")));
        assertThrows(TitleTakenException.class, () -> this.service.save(titled("CONNECTION POOLS")));
        assertEquals(1, this.posts.rows().size());
    }

    @Test
    void testSaveRefusesABlankOrTooLongTitle() {
        assertThrows(ValidationException.class, () -> this.service.save(titled("   ")));
        StringBuilder longTitle = new StringBuilder();
        for (int i = 0; i < 76; i++) {
            longTitle.append('x');
        }
        assertThrows(ValidationException.class, () -> this.service.save(titled(longTitle.toString())));
        assertTrue(this.posts.rows().isEmpty());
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
        comment(first, this.boris, "again by boris on first");

        List<Post> commented = this.service.getWithUserComment("boris");

        // each commented post once (review F2), newest first
        assertEquals(Arrays.asList("second", "first"), slugs(commented));
        assertEquals(Arrays.asList("by boris on second"),
                commented.get(0).getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertEquals(Arrays.asList("by boris on first", "again by boris on first"),
                commented.get(1).getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertTrue(this.service.getWithUserComment("nobody").isEmpty());
    }

    /** The post with this slug as an edit form would send it back: a new object, as from a request */
    private Post edited(String slug) throws Exception {
        PostEntity stored = this.posts.getBySlug(slug).get();
        Post post = new Post();
        post.setId(stored.getId());
        post.setTitle(stored.getTitle());
        post.setSlug(stored.getSlug());
        post.setContent(stored.getContent());
        post.setPublished(stored.isPublished());
        post.setCategory(this.categories.find(stored.getCategoryId()).get());
        post.setTags(this.service.getBySlug(slug).get().getTags());
        return post;
    }

    @Test
    void testUpdateChangesThePostInPlaceInsteadOfInsertingACopy() throws Exception {
        seedFeed();
        int rows = this.posts.rows().size();
        Post post = edited("old");
        post.setTitle("Renamed");
        post.setSlug("renamed");
        post.setContent("New content");
        post.setCategory(this.life);
        post.setUserLogin("boris");

        this.service.update(post);

        assertEquals(rows, this.posts.rows().size());
        PostEntity stored = this.posts.find(post.getId()).get();
        assertEquals("Renamed", stored.getTitle());
        assertEquals("renamed", stored.getSlug());
        assertEquals("New content", stored.getContent());
        assertEquals(this.life.getId(), stored.getCategoryId());
        // the author and the dates of creation and publication are kept
        assertEquals(this.anna.getId(), stored.getUserId());
        assertEquals(Timestamp.valueOf("2026-01-01 10:00:00"), stored.getCreatedAt());
        assertEquals(Timestamp.valueOf("2026-01-02 10:00:00"), stored.getPublishedAt());
        assertNotNull(stored.getUpdatedAt());
        assertFalse(this.posts.getBySlug("old").isPresent());
    }

    @Test
    void testUpdateReplacesTheTags() throws Exception {
        seedFeed();
        Post post = edited("newest");
        post.setTags(Arrays.asList("jdbc", "pools"));

        this.service.update(post);

        assertEquals(Arrays.asList("jdbc", "pools"), this.service.getBySlug("newest").get().getTags());
        long java = this.tags.getByTitle("java").get().getId();
        assertEquals(Arrays.asList("old", "anna-draft"), this.posts.rows().stream()
                .filter(p -> this.tags.isLinked(java, p.getId())).map(PostEntity::getSlug).collect(Collectors.toList()));
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testPublishingADraftDatesItAndUnpublishingClearsTheDate() throws Exception {
        seedFeed();
        Post draft = edited("anna-draft");
        draft.setPublished(true);

        this.service.update(draft);

        PostEntity published = this.posts.getBySlug("anna-draft").get();
        assertTrue(published.isPublished());
        assertNotNull(published.getPublishedAt());
        assertEquals("anna-draft", slugs(this.service.getLatestPost()).get(0));

        Post back = edited("anna-draft");
        back.setPublished(false);
        this.service.update(back);

        assertFalse(this.posts.getBySlug("anna-draft").get().isPublished());
        assertNull(this.posts.getBySlug("anna-draft").get().getPublishedAt());
    }

    @Test
    void testUpdateRefusesAnotherPostsTitleButKeepsItsOwn() throws Exception {
        seedFeed();
        Post post = edited("old");
        post.setTitle("title of NEWEST");

        assertThrows(TitleTakenException.class, () -> this.service.update(post));

        Post same = edited("old");
        same.setTitle("TITLE OF OLD");
        this.service.update(same);
        assertEquals("TITLE OF OLD", this.posts.getBySlug("old").get().getTitle());
    }

    @Test
    void testUpdateOfUnknownPostFails() throws Exception {
        seedFeed();
        Post post = edited("old");
        post.setId(999);
        post.setTitle("A title no post has");

        assertThrows(PostServiceException.class, () -> this.service.update(post));
    }

    @Test
    void testUpdateRejectsInvalidPost() throws Exception {
        seedFeed();
        Post noId = edited("old");
        noId.setId(0);
        Post noTitle = edited("old");
        noTitle.setTitle("");

        assertThrows(ValidationException.class, () -> this.service.update(null));
        assertThrows(ValidationException.class, () -> this.service.update(noId));
        assertThrows(ValidationException.class, () -> this.service.update(noTitle));
        assertEquals("Title of old", this.posts.getBySlug("old").get().getTitle());
    }

    @Test
    void testDeleteRemovesThePostItsCommentsAndItsTagLinksButNotTheTags() throws Exception {
        seedFeed();
        PostEntity newest = this.posts.getBySlug("newest").get();
        PostEntity old = this.posts.getBySlug("old").get();
        comment(newest, this.anna, "on newest");
        comment(old, this.anna, "on old");
        long java = this.tags.getByTitle("java").get().getId();

        this.service.delete(newest.getId());

        assertFalse(this.posts.find(newest.getId()).isPresent());
        assertTrue(this.comments.getByPostId(newest.getId()).isEmpty());
        assertTrue(this.tags.getByPostId(newest.getId()).isEmpty());
        assertEquals(1, this.comments.rows().size());
        assertTrue(this.tags.isLinked(java, old.getId()));
        assertTrue(this.tags.find(java).isPresent());
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testUserPostsOfAnUnknownLoginAreEmpty() throws Exception {
        seedFeed();

        // these threw NoSuchElementException from Optional.get()
        assertTrue(this.service.getUserPost("nobody").isEmpty());
        assertTrue(this.service.getPublishedUserPost("nobody").isEmpty());
    }

}
