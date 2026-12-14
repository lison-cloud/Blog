package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.dto.Sidebar;
import by.bsuir.blog.dto.Sitemap;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeReactionRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

class PostServiceImplTest {

    /** Now, for the service: after every date the tests store, except scheduled ones */
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC);

    private final FakeCategoryRepository categories = new FakeCategoryRepository();
    private final FakeTagRepository tags = new FakeTagRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakeUserRepository users = new FakeUserRepository();
    private final FakePostRepository posts = new FakePostRepository(this.users, this.categories, this.tags,
            this.comments);

    private final FakeReactionRepository reactions = new FakeReactionRepository(this.posts);

    private final FakeTransactions transactions = new FakeTransactions();

    private final PostService service = new PostServiceImpl(this.posts, this.users, this.categories, this.tags,
            this.comments, this.reactions, new PostCommentServiceImpl(this.comments), this.transactions, CLOCK);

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
        category.setTitleEn(title);
        category.setTitleRu(title + " (ru)");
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
                    : this.tags.insert(title);
            this.tags.addPostTag(tagId, post.getId());
        }
        return post;
    }

    private PostCommentEntity comment(PostEntity post, UserEntity author, String text) {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setPostId(post.getId());
        comment.setUserId(author.getId());
        comment.setText(text);
        comment.setPublishedAt(Timestamp.valueOf("2026-05-01 12:00:00"));
        comment.setApproved(true);
        return this.comments.insert(comment);
    }

    /** A stored comment that waits for an admin's approval */
    private PostCommentEntity waitingComment(PostEntity post, UserEntity author, String text) {
        PostCommentEntity comment = comment(post, author, text);
        comment.setApproved(false);
        return comment;
    }

    /** The posts of a page that must exist */
    private static List<Post> items(Optional<Page<Post>> page) {
        assertTrue(page.isPresent(), "no such page");
        return page.get().getItems();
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
    void testSaveStoresTheLanguageAndRefusesAnyOtherThanEnglishOrRussian() throws Exception {
        Post post = new Post();
        post.setUserLogin("anna");
        post.setTitle("Пулы соединений");
        post.setCategory(this.java);
        post.setLanguage("ru");
        this.service.save(post);
        assertEquals("ru", this.posts.find(post.getId()).get().getLanguage());

        for (String language : Arrays.asList(null, "", "de", "RU", "eng")) {
            Post other = new Post();
            other.setUserLogin("anna");
            other.setTitle("Other " + language);
            other.setCategory(this.java);
            other.setLanguage(language);
            assertThrows(ValidationException.class, () -> this.service.save(other), String.valueOf(language));
        }
        assertEquals(1, this.posts.rows().size());
    }

    @Test
    void testTheLanguageReachesTheListsAndThePostPage() throws Exception {
        PostEntity russian = post("russian", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00");
        russian.setLanguage("ru");
        post("english", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-03 10:00:00");

        assertEquals(Arrays.asList("en", "ru"), items(this.service.getLatestPost(1)).stream().map(Post::getLanguage)
                .collect(Collectors.toList()));
        assertEquals("ru", this.service.getBySlug("russian").get().getLanguage());
    }

    @Test
    void testUpdateChangesTheLanguage() throws Exception {
        PostEntity stored = post("pools", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00");
        Post post = this.service.getBySlug("pools").get();
        post.setLanguage("ru");

        this.service.update(post);

        assertEquals("ru", this.posts.find(stored.getId()).get().getLanguage());
        post.setLanguage("fr");
        assertThrows(ValidationException.class, () -> this.service.update(post));
        assertEquals("ru", this.posts.find(stored.getId()).get().getLanguage());
    }

    /** seedFeed, with "newest" and "anna-draft" written in Russian */
    private void seedLanguages() throws Exception {
        seedFeed();
        this.posts.getBySlug("newest").get().setLanguage("ru");
        this.posts.getBySlug("anna-draft").get().setLanguage("ru");
    }

    @Test
    void testEveryListCanBeLimitedToOneLanguage() throws Exception {
        seedLanguages();

        assertEquals(Arrays.asList("newest"), slugs(items(this.service.getLatestPost("ru", 1))));
        assertEquals(Arrays.asList("middle", "old"), slugs(items(this.service.getLatestPost("en", 1))));
        assertEquals(Arrays.asList("newest", "middle", "old"), slugs(items(this.service.getLatestPost(null, 1))));
        assertEquals(Arrays.asList("newest"), slugs(items(this.service.getFeed("ru", 1))));
        assertEquals(Arrays.asList("old"), slugs(items(this.service.getCategoryPost("java", "en", 1))));
        assertEquals(Arrays.asList("newest"), slugs(items(this.service.getTagPost("jdbc", "ru", 1))));
        assertEquals(Arrays.asList("newest"), slugs(items(this.service.getMonthPost(2026, 3, "ru", 1))));
        assertTrue(items(this.service.getMonthPost(2026, 3, "en", 1)).isEmpty(), "a month with no English post");
        assertEquals(Arrays.asList("newest"), slugs(items(this.service.search("Content", 0, "ru", 1))));
        // the author's own list, drafts included, in one language
        assertEquals(Arrays.asList("anna-draft"), slugs(items(this.service.getUserPost("anna", "ru", 1))));
        assertEquals(Arrays.asList("middle", "old"), slugs(items(this.service.getPublishedUserPost("anna", "en", 1))));
        // the count follows the filter, so the pages do too
        assertEquals(1, this.service.getLatestPost("ru", 1).get().getTotal());
        assertFalse(this.service.getLatestPost("ru", 2).isPresent());
    }

    @Test
    void testAListRefusesALanguageThatIsNone() throws Exception {
        seedLanguages();

        for (String language : Arrays.asList("", "de", "RU")) {
            assertThrows(ValidationException.class, () -> this.service.getLatestPost(language, 1), language);
            assertThrows(ValidationException.class, () -> this.service.getCategoryPost("java", language, 1), language);
            assertThrows(ValidationException.class, () -> this.service.search("Content", 0, language, 1), language);
        }
    }

    @Test
    void testTheCardsCarryTheirLikesReadForTheWholePageInOneQuery() throws Exception {
        seedFeed();
        long newest = this.posts.getBySlug("newest").get().getId();
        long old = this.posts.getBySlug("old").get().getId();
        this.reactions.addLike(newest, this.anna.getId(), Timestamp.valueOf("2026-05-01 10:00:00"));
        this.reactions.addLike(newest, this.boris.getId(), Timestamp.valueOf("2026-05-01 10:00:00"));
        this.reactions.addLike(old, this.anna.getId(), Timestamp.valueOf("2026-05-01 10:00:00"));

        List<Post> page = items(this.service.getLatestPost(1));

        assertEquals(Arrays.asList(2L, 0L, 1L), page.stream().map(Post::getLikeCount).collect(Collectors.toList()));
        assertEquals(1, this.reactions.countQueries);
        // a page without posts asks nothing
        items(this.service.getCategoryPost("no-such-category", 1));
        assertEquals(1, this.reactions.countQueries);
    }

    @Test
    void testDeletingAPostDeletesItsLikesAndBookmarksInTheSameTransaction() throws Exception {
        seedFeed();
        long newest = this.posts.getBySlug("newest").get().getId();
        long old = this.posts.getBySlug("old").get().getId();
        this.reactions.addLike(newest, this.anna.getId(), Timestamp.valueOf("2026-05-01 10:00:00"));
        this.reactions.addLike(old, this.anna.getId(), Timestamp.valueOf("2026-05-01 10:00:00"));

        this.reactions.addBookmark(newest, this.boris.getId(), Timestamp.valueOf("2026-05-01 10:00:00"));

        this.service.delete(newest);

        assertTrue(this.reactions.bookmarks().isEmpty());
        assertEquals(1, this.reactions.likes().size());
        assertEquals(old, this.reactions.likes().get(0).postId);
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testSaveStoresPublishedPostWithAuthorCategoryAndTags() throws Exception {
        long existingTag = this.tags.insert("java");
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

        assertEquals(Arrays.asList("newest", "middle", "old"), slugs(items(this.service.getLatestPost(1))));
    }

    @Test
    void testListedPostsCarryAuthorCategoryAndTags() throws Exception {
        seedFeed();

        Post newest = items(this.service.getLatestPost(1)).get(0);

        assertEquals("boris", newest.getUserLogin());
        assertEquals("java", newest.getCategory().getSlug());
        assertEquals(Arrays.asList("java", "jdbc"), newest.getTags());
    }

    @Test
    void testTagPostsArePublishedOnlyNewestFirst() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("newest", "middle"), slugs(items(this.service.getTagPost("jdbc", 1))));
        assertEquals(Arrays.asList("newest", "old"), slugs(items(this.service.getTagPost("java", 1))));
        assertTrue(items(this.service.getTagPost("no-such-tag", 1)).isEmpty());
    }

    @Test
    void testCategoryPostsArePublishedOnlyNewestFirst() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("newest", "old"), slugs(items(this.service.getCategoryPost("java", 1))));
        assertEquals(Arrays.asList("middle"), slugs(items(this.service.getCategoryPost("life", 1))));
        assertTrue(items(this.service.getCategoryPost("no-such-category", 1)).isEmpty());
    }

    @Test
    void testUserPostsForTheAuthorIncludeTheirDraftsNewestFirst() throws Exception {
        seedFeed();

        // drafts are ordered by creation date, published posts by publication date
        assertEquals(Arrays.asList("anna-draft", "middle", "old"),
                slugs(items(this.service.getUserPost("anna", 1))));
        assertEquals(Arrays.asList("newest", "boris-draft"), slugs(items(this.service.getUserPost("boris", 1))));
    }

    @Test
    void testPublishedUserPostsForOtherReadersLeaveOutDrafts() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("middle", "old"), slugs(items(this.service.getPublishedUserPost("anna", 1))));
        assertEquals(Arrays.asList("newest"), slugs(items(this.service.getPublishedUserPost("boris", 1))));
    }

    @Test
    void testNoListShowsADraftToAnyoneButItsAuthor() throws Exception {
        seedFeed();

        for (List<Post> list : Arrays.asList(items(this.service.getLatestPost(1)),
                items(this.service.getTagPost("java", 1)), items(this.service.getTagPost("jdbc", 1)),
                items(this.service.getCategoryPost("java", 1)),
                items(this.service.getCategoryPost("life", 1)), items(this.service.getPublishedUserPost("anna", 1)),
                items(this.service.getPublishedUserPost("boris", 1)))) {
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

        List<Post> commented = this.service.getWithUserComment(this.boris.getId());

        // each commented post once (review F2), newest first
        assertEquals(Arrays.asList("second", "first"), slugs(commented));
        assertEquals(Arrays.asList("by boris on second"),
                commented.get(0).getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertEquals(Arrays.asList("by boris on first", "again by boris on first"),
                commented.get(1).getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        assertTrue(this.service.getWithUserComment(999).isEmpty());
    }

    @Test
    void testPostsWithUserCommentCostOneQueryForThePostsWhateverTheirNumber() throws Exception {
        for (int i = 1; i <= 5; i++) {
            PostEntity post = post("p" + i, i % 2 == 0 ? this.anna : this.boris, this.java,
                    "2026-01-0" + i + " 10:00:00", "2026-01-0" + i + " 11:00:00");
            comment(post, this.boris, "on p" + i);
        }

        List<Post> commented = this.service.getWithUserComment(this.boris.getId());

        assertEquals(5, commented.size());
        assertEquals(1, this.posts.commentedQueries);
        // each post's author comes from the same join, not from a lookup per post
        assertEquals(Arrays.asList("boris", "anna", "boris", "anna"),
                commented.subList(0, 4).stream().map(Post::getUserLogin).collect(Collectors.toList()));
        assertEquals("on p5", commented.get(0).getComments().get(0).getText());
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
        assertEquals("anna-draft", slugs(items(this.service.getLatestPost(1))).get(0));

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
        assertTrue(items(this.service.getUserPost("nobody", 1)).isEmpty());
        assertTrue(items(this.service.getPublishedUserPost("nobody", 1)).isEmpty());
    }

    /** {@code count} published posts by anna in java, tagged "java", one a day from 2026-01-01, then one draft */
    private void seedMany(int count) throws Exception {
        for (int i = 1; i <= count; i++) {
            String day = Timestamp.valueOf("2026-01-01 10:00:00").toLocalDateTime().plusDays(i - 1).toString()
                    .replace('T', ' ') + ":00";
            post("p" + i, this.anna, this.java, day, day, "java");
        }
        post("draft", this.anna, this.java, "2026-12-01 10:00:00", null, "java");
    }

    @Test
    void testPagesSplitTheListNewestFirstWithoutRepeatsOrGaps() throws Exception {
        seedMany(25);

        Page<Post> first = this.service.getLatestPost(1).get();
        Page<Post> third = this.service.getLatestPost(3).get();

        assertEquals(10, first.getItems().size());
        assertEquals("p25", first.getItems().get(0).getSlug());
        assertEquals(25, first.getTotal());
        assertEquals(3, first.getCount());
        assertFalse(first.isNewer());
        assertTrue(first.isOlder());
        assertEquals(Arrays.asList("p5", "p4", "p3", "p2", "p1"), slugs(third.getItems()));
        assertTrue(third.isNewer());
        assertFalse(third.isOlder());

        List<String> all = new java.util.ArrayList<>();
        for (int page = 1; page <= 3; page++) {
            all.addAll(slugs(items(this.service.getLatestPost(page))));
        }
        assertEquals(25, all.stream().distinct().count());
    }

    @Test
    void testPostsWithTheSameDateArePagedByIdNewestFirst() throws Exception {
        for (int i = 1; i <= 12; i++) {
            post("same" + i, this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00");
        }

        assertEquals("same12", items(this.service.getLatestPost(1)).get(0).getSlug());
        assertEquals(Arrays.asList("same2", "same1"), slugs(items(this.service.getLatestPost(2))));
    }

    @Test
    void testAPageOutsideTheListIsEmpty() throws Exception {
        seedMany(20);

        assertTrue(this.service.getLatestPost(2).isPresent());
        assertFalse(this.service.getLatestPost(3).isPresent());
        assertFalse(this.service.getLatestPost(0).isPresent());
        assertFalse(this.service.getLatestPost(-1).isPresent());
        assertFalse(this.service.getTagPost("java", 3).isPresent());
        assertFalse(this.service.getCategoryPost("java", 3).isPresent());
        assertFalse(this.service.getPublishedUserPost("anna", 3).isPresent());
        // anna's own list has her draft too, the 21st post, so a third page
        assertEquals(Arrays.asList("p1"), slugs(items(this.service.getUserPost("anna", 3))));
    }

    @Test
    void testAnEmptyListHasOneEmptyPageAndNoSecond() throws Exception {
        Page<Post> page = this.service.getLatestPost(1).get();

        assertTrue(page.getItems().isEmpty());
        assertEquals(1, page.getCount());
        assertFalse(page.isOlder());
        assertFalse(this.service.getLatestPost(2).isPresent());
    }

    @Test
    void testAPageCostsACountAPageATagAndACommentCountQueryWhateverItsSize() throws Exception {
        seedMany(25);

        this.service.getLatestPost(1);
        assertEquals(1, this.posts.countQueries);
        assertEquals(1, this.posts.pageQueries);
        assertEquals(1, this.tags.postIdsQueries);
        assertEquals(1, this.comments.countQueries);

        this.service.getCategoryPost("java", 3);
        assertEquals(2, this.posts.countQueries);
        assertEquals(2, this.posts.pageQueries);
        assertEquals(2, this.tags.postIdsQueries);
        assertEquals(2, this.comments.countQueries);

        // a page that does not exist stops after the count
        this.service.getTagPost("java", 4);
        assertEquals(3, this.posts.countQueries);
        assertEquals(2, this.posts.pageQueries);
        assertEquals(2, this.tags.postIdsQueries);
        assertEquals(2, this.comments.countQueries);
    }

    @Test
    void testListedPostsCarryTheirNumberOfComments() throws Exception {
        seedFeed();
        PostEntity newest = this.posts.getBySlug("newest").get();
        PostEntity middle = this.posts.getBySlug("middle").get();
        comment(newest, this.anna, "one");
        comment(newest, this.boris, "two");
        comment(newest, this.anna, "three");
        comment(middle, this.boris, "only");

        List<Post> feed = items(this.service.getLatestPost(1));

        assertEquals(Arrays.asList("newest", "middle", "old"), slugs(feed));
        assertEquals(3, feed.get(0).getCommentCount());
        assertEquals(1, feed.get(1).getCommentCount());
        assertEquals(0, feed.get(2).getCommentCount());
        // the same in every list, the author's own with drafts too
        assertEquals(3, items(this.service.getTagPost("jdbc", 1)).get(0).getCommentCount());
        assertEquals(1, items(this.service.getUserPost("anna", 1)).stream()
                .filter(p -> p.getSlug().equals("middle")).findFirst().get().getCommentCount());
    }

    @Test
    void testListedPostsGetTheirOwnTagsInCreationOrder() throws Exception {
        seedFeed();

        List<Post> java = items(this.service.getTagPost("java", 1));

        assertEquals(Arrays.asList("java", "jdbc"), java.get(0).getTags());
        assertEquals(Arrays.asList("java"), java.get(1).getTags());
        assertEquals(Arrays.asList("jdbc"), items(this.service.getCategoryPost("life", 1)).get(0).getTags());
    }

    /** A service whose clock says it is this UTC time */
    private PostService serviceAt(String utc) {
        return new PostServiceImpl(this.posts, this.users, this.categories, this.tags, this.comments,
                this.reactions, new PostCommentServiceImpl(this.comments), this.transactions,
                Clock.fixed(Instant.parse(utc), ZoneOffset.UTC));
    }

    /** The feed of seedFeed() plus "later", published by anna in java with tag java for 2026-07-01 UTC */
    private void seedScheduled() throws Exception {
        seedFeed();
        PostEntity later = post("later", this.anna, this.java, "2026-05-01 10:00:00", null, "java", "jdbc");
        later.setPublished(true);
        later.setPublishedAt(Timestamp.from(Instant.parse("2026-07-01T09:00:00Z")));
    }

    @Test
    void testAScheduledPostIsInNoPublicListBeforeItsDate() throws Exception {
        seedScheduled();

        for (List<Post> list : Arrays.asList(items(this.service.getLatestPost(1)),
                items(this.service.getTagPost("java", 1)), items(this.service.getCategoryPost("java", 1)),
                items(this.service.getPublishedUserPost("anna", 1)))) {
            assertFalse(slugs(list).contains("later"), slugs(list).toString());
        }
        assertEquals(3, this.service.getLatestPost(1).get().getTotal());
    }

    @Test
    void testAScheduledPostIsListedForItsAuthorAsScheduled() throws Exception {
        seedScheduled();

        Post later = items(this.service.getUserPost("anna", 1)).get(0);

        assertEquals("later", later.getSlug());
        assertTrue(later.isScheduled());
        assertTrue(later.isPublished());
        assertFalse(items(this.service.getUserPost("anna", 1)).get(2).isScheduled());
    }

    @Test
    void testAScheduledPostIsMarkedOnItsPage() throws Exception {
        seedScheduled();

        assertTrue(this.service.getBySlug("later").get().isScheduled());
        assertFalse(this.service.getBySlug("newest").get().isScheduled());
        assertFalse(this.service.getBySlug("anna-draft").get().isScheduled());
    }

    @Test
    void testAScheduledPostAppearsOnceItsDateHasCome() throws Exception {
        seedScheduled();

        PostService atTheDate = serviceAt("2026-07-01T09:00:00Z");
        PostService before = serviceAt("2026-07-01T08:59:59Z");

        assertEquals("later", items(atTheDate.getLatestPost(1)).get(0).getSlug());
        assertFalse(items(atTheDate.getLatestPost(1)).get(0).isScheduled());
        assertFalse(atTheDate.getBySlug("later").get().isScheduled());
        assertEquals("later", items(atTheDate.getTagPost("jdbc", 1)).get(0).getSlug());
        assertFalse(slugs(items(before.getLatestPost(1))).contains("later"));
        assertTrue(before.getBySlug("later").get().isScheduled());
    }

    @Test
    void testSavingWithALaterDateSchedulesThePost() throws Exception {
        Post post = titled("Queued");
        post.setPublished(true);
        Timestamp date = Timestamp.from(Instant.parse("2026-08-01T12:00:00Z"));
        post.setPublishedAt(date);

        this.service.save(post);

        PostEntity stored = this.posts.getBySlug("queued").get();
        assertTrue(stored.isPublished());
        assertEquals(date, stored.getPublishedAt());
        assertEquals(Timestamp.from(CLOCK.instant()), stored.getCreatedAt());
        assertTrue(this.service.getBySlug("queued").get().isScheduled());
        assertTrue(items(this.service.getLatestPost(1)).isEmpty());
    }

    @Test
    void testSavingWithoutADateDatesThePostByTheClock() throws Exception {
        Post post = titled("Now");
        post.setPublished(true);

        this.service.save(post);

        assertEquals(Timestamp.from(CLOCK.instant()), this.posts.getBySlug("now").get().getPublishedAt());
        assertFalse(this.service.getBySlug("now").get().isScheduled());
    }

    @Test
    void testADraftIgnoresTheDate() throws Exception {
        Post post = titled("Draft with date");
        post.setPublished(false);
        post.setPublishedAt(Timestamp.from(Instant.parse("2026-08-01T12:00:00Z")));

        this.service.save(post);

        assertNull(this.posts.getBySlug("draft-with-date").get().getPublishedAt());
    }

    @Test
    void testUpdatingCanScheduleAPublishedPostAndKeepsItsDateWithoutOne() throws Exception {
        seedFeed();
        Post newest = edited("newest");
        newest.setPublishedAt(null);
        this.service.update(newest);
        assertEquals(Timestamp.valueOf("2026-03-02 10:00:00"), this.posts.getBySlug("newest").get().getPublishedAt());

        Post later = edited("newest");
        Timestamp date = Timestamp.from(Instant.parse("2026-09-01T00:00:00Z"));
        later.setPublishedAt(date);
        this.service.update(later);

        assertEquals(date, this.posts.getBySlug("newest").get().getPublishedAt());
        assertFalse(slugs(items(this.service.getLatestPost(1))).contains("newest"));
    }

    @Test
    void testDatesAreWholeSecondsSoThatMySqlCannotRoundThemIntoTheFuture() throws Exception {
        Post post = titled("Just now");
        post.setPublished(true);

        serviceAt("2026-06-01T12:00:00.700Z").save(post);

        PostEntity stored = this.posts.getBySlug("just-now").get();
        assertEquals(Timestamp.from(Instant.parse("2026-06-01T12:00:00Z")), stored.getPublishedAt());
        assertEquals(Timestamp.from(Instant.parse("2026-06-01T12:00:00Z")), stored.getCreatedAt());
        assertEquals("just-now", items(serviceAt("2026-06-01T12:00:00.800Z").getLatestPost(1)).get(0).getSlug());
    }

    @Test
    void testSearchFindsTitleAndTextIgnoringCaseAmongPublishedPosts() throws Exception {
        seedScheduled();
        PostEntity old = this.posts.getBySlug("old").get();
        old.setContent("All about JDBC pools");

        assertEquals(Arrays.asList("old"), slugs(items(this.service.search("jdbc POOLS", 0, 1))));
        assertEquals(Arrays.asList("newest", "middle", "old"), slugs(items(this.service.search("title of", 0, 1))));
        assertTrue(items(this.service.search("nothing like this", 0, 1)).isEmpty());
    }

    @Test
    void testSearchShowsTheViewersOwnDraftsAndScheduledPostsOnly() throws Exception {
        seedScheduled();

        assertEquals(Arrays.asList("newest", "middle", "old"), slugs(items(this.service.search("Title", 0, 1))));
        assertEquals(Arrays.asList("later", "anna-draft", "newest", "middle", "old"),
                slugs(items(this.service.search("Title", this.anna.getId(), 1))));
        assertFalse(slugs(items(this.service.search("Title", this.boris.getId(), 1))).contains("later"));
        assertTrue(slugs(items(this.service.search("Title", this.boris.getId(), 1))).contains("boris-draft"));
    }

    @Test
    void testSearchTrimsAndCutsTheTextAndRefusesABlankOne() throws Exception {
        seedFeed();

        assertEquals(Arrays.asList("newest"), slugs(items(this.service.search("  of newest  ", 0, 1))));
        StringBuilder longText = new StringBuilder("Title of newest");
        while (longText.length() <= PostService.MAX_SEARCH_LENGTH) {
            longText.append(" and more");
        }
        // cut to 100 characters, which still do not occur in the post
        assertTrue(items(this.service.search(longText.toString(), 0, 1)).isEmpty());
        assertThrows(ValidationException.class, () -> this.service.search("   ", 0, 1));
        assertThrows(ValidationException.class, () -> this.service.search(null, 0, 1));
        assertFalse(this.service.search("Title", 0, 2).isPresent());
    }
    @Test
    void testTheTagIndexCountsOnlyVisiblePostsAndHidesTagsOfDraftsOnly() throws Exception {
        post("one", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-01 10:00:00", "java", "jdbc");
        post("two", this.boris, this.java, "2026-01-02 10:00:00", "2026-01-02 10:00:00", "Java");
        post("draft", this.anna, this.java, "2026-01-03 10:00:00", null, "java", "secret");
        post("later", this.anna, this.java, "2026-01-04 10:00:00", "2026-07-01 09:00:00", "java", "upcoming");

        List<TagCount> index = this.service.getTagIndex();

        assertEquals(Arrays.asList("java", "jdbc"), index.stream().map(TagCount::getTitle).collect(Collectors.toList()));
        assertEquals(2, index.get(0).getPosts(), "the draft and the scheduled post are not counted");
        assertEquals(1, index.get(1).getPosts());

        // after the scheduled post's date it counts, and its tag appears
        List<TagCount> later = serviceAt("2026-07-02T00:00:00Z").getTagIndex();
        assertEquals(Arrays.asList("java", "jdbc", "upcoming"),
                later.stream().map(TagCount::getTitle).collect(Collectors.toList()));
        assertEquals(3, later.get(0).getPosts());
    }


    private long idOf(String slug) throws Exception {
        return this.posts.getBySlug(slug).get().getId();
    }

    @Test
    void testRelatedPostsShareTheCategoryOrATagNewestFirstWithoutThePostItself() throws Exception {
        seedFeed();

        // newest is in java with java and jdbc: old is in java, middle (in life) has jdbc
        assertEquals(Arrays.asList("middle", "old"), slugs(this.service.getRelated(idOf("newest"))));
        // middle is in life with jdbc: only newest shares the tag; boris-draft in life is a draft
        assertEquals(Arrays.asList("newest"), slugs(this.service.getRelated(idOf("middle"))));
        Post related = this.service.getRelated(idOf("old")).get(0);
        assertEquals("newest", related.getSlug());
        assertEquals("boris", related.getUserLogin());
        assertEquals("java", related.getCategory().getSlug());
    }

    @Test
    void testRelatedPostsLeaveOutDraftsAndScheduledPostsUntilTheirDate() throws Exception {
        seedScheduled();

        // anna-draft (java, java) and later (java, scheduled) are related to old but hidden
        assertEquals(Arrays.asList("newest"), slugs(this.service.getRelated(idOf("old"))));
        assertEquals(Arrays.asList("later", "newest"),
                slugs(serviceAt("2026-07-01T09:00:00Z").getRelated(idOf("old"))));
        // a draft's page lists the posts the public sees
        assertEquals(Arrays.asList("newest", "old"), slugs(this.service.getRelated(idOf("anna-draft"))));
    }

    @Test
    void testRelatedPostsAreAtMostFiveAndCostOneQuery() throws Exception {
        seedMany(8);
        int pages = this.posts.pageQueries;

        List<Post> related = this.service.getRelated(idOf("p1"));

        assertEquals(PostService.RELATED_POSTS, related.size());
        assertEquals(Arrays.asList("p8", "p7", "p6", "p5", "p4"), slugs(related));
        assertEquals(pages + 1, this.posts.pageQueries);
        assertEquals(0, this.posts.countQueries);
    }

    @Test
    void testAPostWithNothingRelatedHasAnEmptyList() throws Exception {
        PostEntity alone = post("alone", this.anna, this.life, "2026-01-01 10:00:00", "2026-01-01 10:00:00", "solo");
        post("other", this.anna, this.java, "2026-01-02 10:00:00", "2026-01-02 10:00:00", "java");

        assertTrue(this.service.getRelated(alone.getId()).isEmpty());
        assertThrows(ValidationException.class, () -> this.service.getRelated(0));
    }


    @Test
    void testTheFeedListsPinnedVisiblePostsFirstAndCountsEveryPostOnce() throws Exception {
        seedMany(12);
        this.posts.getBySlug("p2").get().setPinned(true);
        this.posts.getBySlug("p5").get().setPinned(true);
        // pinned but hidden: a draft
        this.posts.getBySlug("draft").get().setPinned(true);

        Page<Post> first = this.service.getFeed(1).get();
        Page<Post> second = this.service.getFeed(2).get();

        assertEquals(Arrays.asList("p5", "p2", "p12", "p11", "p10", "p9", "p8", "p7", "p6", "p4"),
                slugs(first.getItems()));
        assertTrue(first.getItems().get(0).isPinned());
        assertFalse(first.getItems().get(2).isPinned());
        assertEquals(Arrays.asList("p3", "p1"), slugs(second.getItems()));
        assertEquals(12, first.getTotal());
        // the other lists keep their order
        assertEquals("p12", items(this.service.getLatestPost(1)).get(0).getSlug());
        assertEquals("p12", items(this.service.getTagPost("java", 1)).get(0).getSlug());
    }

    @Test
    void testAPinnedScheduledPostJoinsTheTopOfTheFeedAtItsDate() throws Exception {
        seedScheduled();
        this.posts.getBySlug("later").get().setPinned(true);

        assertEquals("newest", items(this.service.getFeed(1)).get(0).getSlug());
        assertEquals("later", items(serviceAt("2026-07-01T09:00:00Z").getFeed(1)).get(0).getSlug());
    }

    @Test
    void testSetPinnedChangesOnlyTheFlagAndSaysWhetherThePostExists() throws Exception {
        PostEntity post = post("p", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-01 10:00:00", "java");

        assertTrue(this.service.setPinned(post.getId(), true));
        assertTrue(this.posts.getBySlug("p").get().isPinned());
        assertTrue(this.service.getBySlug("p").get().isPinned());
        assertTrue(this.service.setPinned(post.getId(), false));
        assertFalse(this.posts.getBySlug("p").get().isPinned());
        assertEquals(2, this.posts.pinnedUpdates);

        assertFalse(this.service.setPinned(999, true));
        assertEquals(2, this.posts.pinnedUpdates);
        assertThrows(ValidationException.class, () -> this.service.setPinned(0, true));
    }

    @Test
    void testUpdatingAPostKeepsItsPin() throws Exception {
        PostEntity stored = post("p", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-01 10:00:00", "java");
        stored.setPinned(true);
        Post post = this.service.getBySlug("p").get();
        post.setTitle("Another title");

        this.service.update(post);

        assertTrue(this.posts.getBySlug("p").get().isPinned());
    }


    @Test
    void testAMonthListsTheVisiblePostsPublishedInIt() throws Exception {
        seedScheduled();
        post("march-first", this.anna, this.life, "2026-02-20 10:00:00", "2026-03-01 00:00:00");
        post("february-last", this.anna, this.life, "2026-02-20 10:00:00", "2026-02-28 23:59:59");

        // newest (03-02) and march-first; the draft created in March has no publication date
        assertEquals(Arrays.asList("newest", "march-first"), slugs(items(this.service.getMonthPost(2026, 3, 1))));
        assertEquals(Arrays.asList("february-last", "middle"), slugs(items(this.service.getMonthPost(2026, 2, 1))));
        // later is scheduled for July
        assertEquals(0, this.service.getMonthPost(2026, 7, 1).get().getTotal());
        assertEquals(Arrays.asList("later"),
                slugs(items(serviceAt("2026-07-01T09:00:00Z").getMonthPost(2026, 7, 1))));
        assertFalse(this.service.getMonthPost(2026, 3, 2).isPresent());
    }

    @Test
    void testAMonthOutOfRangeIsAValidationError() {
        for (int[] month : new int[][] { { 2026, 0 }, { 2026, 13 }, { 999, 1 }, { 10000, 1 }, { -1, 5 } }) {
            assertThrows(ValidationException.class, () -> this.service.getMonthPost(month[0], month[1], 1),
                    Arrays.toString(month));
        }
    }

    @Test
    void testTheLastMonthOfTheRangeHasNoUpperBound() throws Exception {
        assertEquals(0, this.service.getMonthPost(PostService.MAX_YEAR, 12, 1).get().getTotal());
        assertEquals(0, this.service.getMonthPost(PostService.MIN_YEAR, 1, 1).get().getTotal());
    }


    @Test
    void testTheSidebarCountsOnlyThePostsThePublicSees() throws Exception {
        seedScheduled();

        Sidebar sidebar = this.service.getSidebar();

        // java: old and newest (anna-draft and later hidden); life: middle (boris-draft hidden)
        assertEquals(Arrays.asList("java", "life"),
                sidebar.getCategories().stream().map(Category::getSlug).collect(Collectors.toList()));
        assertEquals(2, sidebar.getCategories().get(0).getPosts());
        assertEquals(1, sidebar.getCategories().get(1).getPosts());
        assertEquals("Java (ru)", sidebar.getCategories().get(0).titleIn("ru"));
        // jdbc: newest and middle; java: old and newest; equal counts by title
        assertEquals(Arrays.asList("java", "jdbc"),
                sidebar.getTags().stream().map(TagCount::getTitle).collect(Collectors.toList()));
        assertEquals(Arrays.asList("2026-3 1", "2026-2 1", "2026-1 1"), sidebar.getMonths().stream()
                .map(m -> m.getYear() + "-" + m.getMonth() + " " + m.getPosts()).collect(Collectors.toList()));

        // at its date the scheduled post is counted: java, jdbc, July
        Sidebar later = serviceAt("2026-07-01T09:00:00Z").getSidebar();
        assertEquals(3, later.getCategories().get(0).getPosts());
        assertEquals(2026, later.getMonths().get(0).getYear());
        assertEquals(7, later.getMonths().get(0).getMonth());
        assertEquals(3, later.getTags().get(0).getPosts());
    }

    @Test
    void testTheSidebarListsTheTenMostUsedTagsInThreeQueries() throws Exception {
        for (int i = 1; i <= 12; i++) {
            String[] tags = new String[i];
            for (int t = 0; t < i; t++) {
                tags[t] = "tag" + (char) ('a' + t);
            }
            post("p" + i, this.anna, this.java, "2026-01-01 10:00:00", "2026-01-0" + (1 + i % 9) + " 10:00:00", tags);
        }

        Sidebar sidebar = this.service.getSidebar();

        // taga is on 12 posts, tagb on 11, ... tagl on 1
        assertEquals(PostService.SIDEBAR_TAGS, sidebar.getTags().size());
        assertEquals("taga", sidebar.getTags().get(0).getTitle());
        assertEquals(12, sidebar.getTags().get(0).getPosts());
        assertEquals("tagj", sidebar.getTags().get(9).getTitle());
        assertEquals(1, this.categories.countQueries);
        assertEquals(1, this.posts.monthQueries);
    }

    @Test
    void testTheSitemapListsOnlyWhatThePublicSeesInFourQueries() throws Exception {
        seedScheduled();
        // an edit after publication makes the post the most recently changed
        PostEntity middle = this.posts.getBySlug("middle").get();
        middle.setUpdatedAt(Timestamp.from(Instant.parse("2026-04-01T08:00:00Z")));

        Sitemap sitemap = this.service.getSitemap();

        assertEquals(Arrays.asList("middle", "newest", "old"),
                sitemap.getPosts().stream().map(SitemapPost::getSlug).collect(Collectors.toList()));
        assertEquals(Timestamp.from(Instant.parse("2026-04-01T08:00:00Z")), sitemap.getPosts().get(0).getLastModified());
        assertEquals(Arrays.asList("java", "life"),
                sitemap.getCategories().stream().map(Category::getSlug).collect(Collectors.toList()));
        assertEquals(Arrays.asList("java", "jdbc"),
                sitemap.getTags().stream().map(TagCount::getTitle).collect(Collectors.toList()));
        assertEquals(3, sitemap.getMonths().size());
        assertEquals(1, this.posts.sitemapQueries);
        assertEquals(1, this.posts.monthQueries);
        assertEquals(1, this.categories.countQueries);

        // at its date the scheduled post is listed
        assertTrue(serviceAt("2026-07-01T09:00:00Z").getSitemap().getPosts().stream()
                .anyMatch(post -> "later".equals(post.getSlug())));
    }

    @Test
    void testAnUpdateBeforePublicationDoesNotDateThePost() throws Exception {
        PostEntity post = post("early-edit", this.anna, this.java, "2026-01-01 10:00:00", "2026-02-01 10:00:00");
        post.setUpdatedAt(Timestamp.valueOf("2026-01-15 10:00:00"));

        assertEquals(Timestamp.valueOf("2026-02-01 10:00:00"), this.service.getSitemap().getPosts().get(0).getLastModified());
    }

    @Test
    void testAnEmptyBlogHasAnEmptySidebar() throws Exception {
        Sidebar sidebar = this.service.getSidebar();

        assertTrue(sidebar.getCategories().isEmpty());
        assertTrue(sidebar.getTags().isEmpty());
        assertTrue(sidebar.getMonths().isEmpty());
    }

    /** A text of this many words */
    private static String words(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(i % 20 == 19 ? "word\n\n" : "word ");
        }
        return text.toString();
    }

    @Test
    void testSaveAndUpdateStoreTheWordCountOfTheText() throws Exception {
        Post post = new Post();
        post.setUserLogin("anna");
        post.setTitle("Counted");
        post.setContent("# Heading\n\nA *short* [text](https://example.com/a/b) - with `code`.");
        post.setCategory(this.java);
        post.setPublished(true);
        this.service.save(post);
        // Heading, A, short, text, with, code; not the address, the markup or the lone dash
        assertEquals(6, this.posts.find(post.getId()).get().getWordCount());

        Post edited = edited(post.getSlug());
        edited.setContent(words(450));
        this.service.update(edited);
        assertEquals(450, this.posts.find(post.getId()).get().getWordCount());
    }

    @Test
    void testPostsCarryTheirReadingTimeFromTheStoredCountNotTheCutBody() throws Exception {
        PostEntity longPost = post("long", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00");
        // the list reads only the first 2000 characters, about 400 of these words
        longPost.setContent(words(1000));
        longPost.setWordCount(1000);
        PostEntity shortPost = post("short", this.anna, this.java, "2026-01-01 11:00:00", "2026-01-02 11:00:00");
        shortPost.setWordCount(3);

        List<Post> listed = items(this.service.getLatestPost(1));
        assertEquals(1, listed.get(0).getReadingMinutes(), "at least a minute");
        assertEquals(5, listed.get(1).getReadingMinutes(), "1000 words at 200 a minute");
        assertEquals(5, this.service.getBySlug("long").get().getReadingMinutes());
    }

    /** anna: two visible posts, a draft and a scheduled post; boris: a draft; comments by boris on each */
    private void seedAuthor() throws Exception {
        PostEntity visible = post("visible", this.anna, this.java, "2026-01-01 10:00:00", "2026-01-02 10:00:00");
        post("visible2", this.anna, this.java, "2026-01-03 10:00:00", "2026-01-04 10:00:00");
        PostEntity draft = post("draft", this.anna, this.java, "2026-02-01 10:00:00", null);
        PostEntity scheduled = post("scheduled", this.anna, this.java, "2026-02-01 10:00:00", "2026-12-01 10:00:00");
        PostEntity borisDraft = post("boris-draft", this.boris, this.java, "2026-02-01 10:00:00", null);
        comment(visible, this.boris, "on a visible post");
        comment(draft, this.boris, "on anna's draft");
        comment(scheduled, this.boris, "on anna's scheduled post");
        comment(borisDraft, this.boris, "on his own draft");
    }

    @Test
    void testAuthorCountsLeaveOutDraftsAndScheduledPostsForOtherReaders() throws Exception {
        seedAuthor();
        AuthorCounts anonymous = this.service.getAuthorCounts(this.anna.getId(), 0, false);
        assertEquals(2, anonymous.getPosts());
        assertEquals(0, anonymous.getComments());
        assertEquals(2, this.service.getAuthorCounts(this.anna.getId(), this.boris.getId(), false).getPosts());

        // boris's comments: on the visible post for anyone, on his own draft for him, on all for an admin
        assertEquals(1, this.service.getAuthorCounts(this.boris.getId(), 0, false).getComments());
        assertEquals(3, this.service.getAuthorCounts(this.boris.getId(), this.anna.getId(), false).getComments(),
                "anna also sees his comments on her draft and her scheduled post");
        assertEquals(2, this.service.getAuthorCounts(this.boris.getId(), this.boris.getId(), false).getComments());
        assertEquals(4, this.service.getAuthorCounts(this.boris.getId(), 99, true).getComments());
    }

    /**
     * Decision 11: a comment waiting for approval is counted for its author and admins only, on the
     * author page as on the Comments tab; cards count approved comments only
     */
    @Test
    void testWaitingCommentsAreCountedOnlyForTheirAuthorAndAdmins() throws Exception {
        seedAuthor();
        PostEntity visible = this.posts.rows().stream().filter(p -> "visible".equals(p.getSlug())).findFirst().get();
        waitingComment(visible, this.boris, "waiting");

        assertEquals(1, this.service.getAuthorCounts(this.boris.getId(), 0, false).getComments());
        assertEquals(1, this.service.getAuthorCounts(this.boris.getId(), 77, false).getComments(), "another member");
        assertEquals(3, this.service.getAuthorCounts(this.boris.getId(), this.boris.getId(), false).getComments());
        assertEquals(5, this.service.getAuthorCounts(this.boris.getId(), 99, true).getComments());

        Post card = this.service.getLatestPost(1).get().getItems().stream().filter(p -> p.getId() == visible.getId())
                .findFirst().get();
        assertEquals(1, card.getCommentCount(), "the waiting comment is not counted on the card");
    }

    @Test
    void testAnAuthorCountsAllTheirOwnPostsInOneQuery() throws Exception {
        seedAuthor();
        int before = this.posts.authorQueries;
        AuthorCounts own = this.service.getAuthorCounts(this.anna.getId(), this.anna.getId(), false);
        assertEquals(4, own.getPosts());
        assertEquals(1, this.posts.authorQueries - before);
        // an admin sees the posts as the Posts tab lists them for anyone but the author
        assertEquals(2, this.service.getAuthorCounts(this.anna.getId(), 99, true).getPosts());
        assertThrows(ValidationException.class, () -> this.service.getAuthorCounts(0, 0, false));
    }

}
