package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.dto.Sidebar;
import by.bsuir.blog.dto.Sitemap;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.Failing;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.ReactionRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.impl.CategoryRepositoryImpl;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.ReactionRepositoryImpl;
import by.bsuir.blog.repository.impl.TagRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

/** {@link PostServiceImpl} on the real repositories and MySQL: writing posts with their tags */
class PostServiceImplIT {

    private static final String COUNT_POSTS = "SELECT COUNT(*) FROM blog.post";
    private static final String COUNT_TAGS = "SELECT COUNT(*) FROM blog.tag";
    private static final String COUNT_LINKS = "SELECT COUNT(*) FROM blog.post_tag";

    private IntegrationDatabase db;
    private PostRepository posts;
    private TagRepository tags;
    private CategoryRepository categories;
    private PostCommentRepository comments;
    private ReactionRepository reactions;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.posts = new PostRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.tags = new TagRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.categories = new CategoryRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.comments = new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.reactions = new ReactionRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private PostService service(PostRepository posts, TagRepository tags) {
        return new PostServiceImpl(posts, new UserRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                this.categories, tags, this.comments, this.reactions, new PostCommentServiceImpl(this.comments),
                new TransactionsImpl(this.db.entityManagerFactory().transactionManager()), Clock.systemUTC());
    }

    private PostService service() {
        return service(this.posts, this.tags);
    }

    /** A published post by writer in category develop, as the editor sends it; its title gives this slug */
    private Post post(String slug, String... tags) throws Exception {
        Post post = new Post();
        post.setUserLogin("writer");
        post.setTitle(slug);
        post.setContent("Content of " + slug);
        post.setCategory(this.categories.getBySlug("develop").get());
        post.setTags(Arrays.asList(tags));
        post.setPublished(true);
        return post;
    }

    @Test
    void testSaveStoresPostWithExistingAndNewTags() throws Exception {
        long tagCount = this.db.count(COUNT_TAGS);

        service().save(post("pools", "Java", "Kotlin"));

        Post stored = service().getBySlug("pools").get();
        assertEquals("writer", stored.getUserLogin());
        assertEquals("develop", stored.getCategory().getSlug());
        assertEquals(Arrays.asList("Java", "Kotlin"), stored.getTags());
        assertNotNull(stored.getPublishedAt());
        assertEquals(tagCount + 1, this.db.count(COUNT_TAGS));
        assertTrue(service().getLatestPost(1).get().getItems().get(0).getSlug().equals("pools"));
    }

    @Test
    void testSaveThatFailsAfterThePostInsertLeavesNoPostTagOrLink() throws Exception {
        long postCount = this.db.count(COUNT_POSTS);
        long tagCount = this.db.count(COUNT_TAGS);
        long linkCount = this.db.count(COUNT_LINKS);
        PostService failing = service(this.posts, Failing.on(TagRepository.class, this.tags, "addPostTag", 2));

        assertThrows(PostServiceException.class, () -> failing.save(post("pools", "Kotlin", "Scala")));

        assertEquals(postCount, this.db.count(COUNT_POSTS));
        assertEquals(tagCount, this.db.count(COUNT_TAGS));
        assertEquals(linkCount, this.db.count(COUNT_LINKS));
    }

    @Test
    void testUpdateChangesTheStoredPostAndItsTags() throws Exception {
        Post post = service().getBySlug("599503").get();
        post.setTitle("C# and .NET reading list");
        post.setCategory(this.categories.getBySlug("admin").get());
        post.setTags(Arrays.asList("C#", "Reading"));

        service().update(post);

        assertEquals(4, this.db.count(COUNT_POSTS));
        Post stored = service().getBySlug("599503").get();
        assertEquals("C# and .NET reading list", stored.getTitle());
        assertEquals("admin", stored.getCategory().getSlug());
        assertEquals("alexey", stored.getUserLogin());
        assertEquals(Arrays.asList("C#", "Reading"), stored.getTags());
        assertNotNull(stored.getUpdatedAt());
        assertEquals(Timestamp.valueOf("2021-01-07 14:00:00"), stored.getPublishedAt());
    }

    @Test
    void testUpdateThatFailsWhileLinkingTagsLeavesThePostAsItWas() throws Exception {
        Post post = service().getBySlug("599503").get();
        post.setTitle("C# and .NET reading list");
        post.setTags(Arrays.asList("C#", "Reading"));
        PostService failing = service(this.posts, Failing.on(TagRepository.class, this.tags, "addPostTag", 2));

        assertThrows(PostServiceException.class, () -> failing.update(post));

        Post stored = service().getBySlug("599503").get();
        assertEquals("The most interesting C# / .NET blogs and websites", stored.getTitle());
        assertEquals(Arrays.asList("C#", ".NET"), stored.getTags());
        assertTrue(stored.getUpdatedAt() == null);
    }

    @Test
    void testDeleteRemovesThePostWithItsCommentsAndTagLinks() throws Exception {
        long tagCount = this.db.count(COUNT_TAGS);

        service().delete(3);

        assertEquals(3, this.db.count(COUNT_POSTS));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_p_id = 3"));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_tag WHERE pt_p_id = 3"));
        assertEquals(tagCount, this.db.count(COUNT_TAGS));
        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.post_comment"));
        assertEquals(5, this.db.count(COUNT_LINKS));
    }

    @Test
    void testDeleteRemovesThePostsLikesAndBookmarksFirst() throws Exception {
        this.reactions.addLike(3, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        this.reactions.addLike(3, 2, Timestamp.valueOf("2026-12-01 10:00:00"));
        this.reactions.addLike(4, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        this.reactions.addBookmark(3, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        Post card = service().getLatestPost(1).get().getItems().stream().filter(p -> p.getId() == 3).findFirst().get();
        assertEquals(2, card.getLikeCount());

        service().delete(3);

        assertEquals(3, this.db.count(COUNT_POSTS));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_like WHERE pl_p_id = 3"));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_like"));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.bookmark"));
    }

    @Test
    void testADeleteThatFailsAtThePostRowKeepsItsLikesAndBookmarks() throws Exception {
        this.reactions.addLike(3, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        this.reactions.addBookmark(3, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        PostService failing = service(Failing.on(PostRepository.class, this.posts, "removeById", 1), this.tags);

        assertThrows(PostServiceException.class, () -> failing.delete(3));

        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_like WHERE pl_p_id = 3"));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.bookmark WHERE b_p_id = 3"));
    }

    @Test
    void testDeleteThatFailsAtThePostRowKeepsItsCommentsAndTags() throws Exception {
        PostService failing = service(Failing.on(PostRepository.class, this.posts, "removeById", 1), this.tags);

        assertThrows(PostServiceException.class, () -> failing.delete(3));

        assertEquals(4, this.db.count(COUNT_POSTS));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_p_id = 3"));
        assertEquals(3, this.db.count("SELECT COUNT(*) FROM blog.post_tag WHERE pt_p_id = 3"));
    }

    @Test
    void testTakenTitleIsAValidationErrorAndStoresNothing() throws Exception {
        long tagCount = this.db.count(COUNT_TAGS);
        Post sameTitle = post("new-slug", "Kotlin");
        sameTitle.setTitle("THE MOST INTERESTING C# / .NET BLOGS AND WEBSITES");

        // MySQL compares titles without case
        assertThrows(TitleTakenException.class, () -> service().save(sameTitle));

        assertEquals(4, this.db.count(COUNT_POSTS));
        assertEquals(tagCount, this.db.count(COUNT_TAGS));
    }

    @Test
    void testSlugIsMadeFromTheTitleAndNumberedWhileTaken() throws Exception {
        Post russian = post("x");
        russian.setTitle("Пулы соединений: как это работает?");
        // the seeded post 3 has the slug 599503, so a post titled so gets the next free one
        Post taken = post("599503");
        Post first = post("Ёлки и палки");
        Post second = post("Ёлки, и палки!");
        Post third = post("ёлки - и - палки");

        service().save(russian);
        service().save(taken);
        service().save(first);
        service().save(second);
        service().save(third);

        assertEquals("puly-soedineniy-kak-eto-rabotaet", russian.getSlug());
        assertEquals("599503-2", taken.getSlug());
        assertEquals("elki-i-palki", first.getSlug());
        assertEquals("elki-i-palki-2", second.getSlug());
        assertEquals("elki-i-palki-3", third.getSlug());
        assertEquals("Ёлки, и палки!", service().getBySlug("elki-i-palki-2").get().getTitle());
        assertEquals(9, this.db.count(COUNT_POSTS));
    }

    @Test
    void testUpdateToAnotherPostsSlugIsAValidationError() throws Exception {
        Post post = service().getBySlug("599503").get();
        post.setSlug("228603");

        assertThrows(ValidationException.class, () -> service().update(post));
        assertTrue(service().getBySlug("599503").isPresent());
    }

    @Test
    void testTheCommentsTabCostsTwoStatementsWhateverItsSize() throws Exception {
        // Andrey2008 has seeded comments on posts 1 and 3; add more posts and comments
        for (int i = 1; i <= 6; i++) {
            Post post = post("commented-" + i);
            service().save(post);
            for (int c = 0; c < 2; c++) {
                PostCommentEntity comment = new PostCommentEntity();
                comment.setPostId(post.getId());
                comment.setUserId(6); // Andrey2008
                comment.setText("comment " + c + " on " + i);
                comment.setPublishedAt(Timestamp.valueOf("2026-11-2" + c + " 10:00:00"));
                comment.setApproved(true);
                this.comments.add(comment);
            }
        }
        PostService service = service();
        this.db.statements();

        List<Post> posts = service.getWithUserComment(6);

        // the posts with their authors and categories in one join, and all of the user's comments
        assertEquals(2, this.db.statements());
        assertEquals(8, posts.size());
        assertEquals("writer", posts.get(0).getUserLogin());
        assertEquals(Arrays.asList("comment 0 on 6", "comment 1 on 6"),
                posts.get(0).getComments().stream().map(PostComment::getText).collect(Collectors.toList()));
        // a user who commented on nothing costs only the first
        assertTrue(service.getWithUserComment(3).isEmpty());
        assertEquals(1, this.db.statements());
    }

    @Test
    void testEveryListPageCostsFiveStatementsWhateverItsSize() throws Exception {
        // 26 published posts by writer in develop with two tags each, 4 of them seeded
        for (int i = 1; i <= 22; i++) {
            service().save(post("page-" + i, "Java", "Tag " + i));
        }
        PostService service = service();
        this.db.statements();

        // the count, one join for the posts with their authors and categories, one IN query for the
        // tags, one for the numbers of comments and one for the numbers of likes (S14)
        assertEquals(10, service.getLatestPost(1).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(6, service.getLatestPost(3).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(10, service.getCategoryPost("develop", 2).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(3, service.getTagPost("Java", 3).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(10, service.getFeed(1).get().getItems().size());
        assertEquals(5, this.db.statements());
        // the 22 posts saved now are this month's
        assertEquals(2, service.getMonthPost(Instant.now().atZone(ZoneOffset.UTC).getYear(),
                Instant.now().atZone(ZoneOffset.UTC).getMonthValue(), 3).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(10, service.getUserPost("writer", 1).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(3, service.getPublishedUserPost("writer", 3).get().getItems().size());
        assertEquals(5, this.db.statements());
        // filtered by the posts' language (S9): the same statements, the filter in their WHERE
        assertEquals(2, service.getLatestPost("ru", 1).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(10, service.getCategoryPost("develop", "en", 1).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(2, service.search("Content of page", 0, "en", 3).get().getItems().size());
        assertEquals(5, this.db.statements());
        // a member's saved posts (S14) are a list page like the others
        for (long id = 5; id <= 16; id++) {
            this.reactions.addBookmark(id, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        }
        this.db.statements();
        assertEquals(10, service.getSavedPost(6, null, 1).get().getItems().size());
        assertEquals(5, this.db.statements());
        assertEquals(2, service.getSavedPost(6, "en", 2).get().getItems().size());
        assertEquals(5, this.db.statements());
        // a page past the last costs only the count
        assertTrue(!service.getLatestPost(4).isPresent());
        assertEquals(1, this.db.statements());
    }

    /**
     * The author page's counts on MySQL, in one statement: writer has the seeded post 1, a draft and a
     * scheduled post; Andrey2008 (user 6) commented on posts 1 and 3, and here on the draft too
     */
    @Test
    void testAuthorCountsHideDraftsAndScheduledPostsFromOtherReadersInOneStatement() throws Exception {
        Post draft = post("writer-draft");
        draft.setPublished(false);
        service().save(draft);
        Post scheduled = post("writer-scheduled");
        scheduled.setPublishedAt(Timestamp.valueOf("2030-01-01 00:00:00"));
        service().save(scheduled);
        PostCommentEntity comment = new PostCommentEntity();
        comment.setPostId(draft.getId());
        comment.setUserId(6);
        comment.setText("on the draft");
        comment.setPublishedAt(Timestamp.valueOf("2026-01-01 00:00:00"));
        comment.setApproved(true);
        this.comments.add(comment);
        PostService service = service();
        this.db.statements();

        AuthorCounts anonymous = service.getAuthorCounts(2, 0, false);
        assertEquals(1, this.db.statements());
        assertEquals(1, anonymous.getPosts());
        assertEquals(3, service.getAuthorCounts(2, 2, false).getPosts(), "the author counts their own");
        assertEquals(1, service.getAuthorCounts(2, 1, true).getPosts(), "an admin, as the Posts tab");

        assertEquals(2, service.getAuthorCounts(6, 0, false).getComments(), "not the one on the draft");
        assertEquals(3, service.getAuthorCounts(6, 2, false).getComments(), "the draft's author sees it");
        assertEquals(3, service.getAuthorCounts(6, 1, true).getComments(), "and an admin");
    }

    /**
     * Decision 11 on MySQL: comments waiting for approval are counted on no card and only for their
     * author and admins on the author page, and the pages keep their statements (the condition is in
     * the same queries)
     */
    @Test
    void testWaitingCommentsAreLeftOutOfThePublicCountsWithoutAnotherStatement() throws Exception {
        // Andrey2008 (6) has the seeded approved comment on post 1; alexey (3) none yet
        for (long userId : new long[] { 3, 3, 6 }) {
            PostCommentEntity comment = new PostCommentEntity();
            comment.setPostId(1);
            comment.setUserId(userId);
            comment.setText("waiting by " + userId);
            comment.setPublishedAt(Timestamp.valueOf("2026-11-25 10:00:00"));
            comment.setApproved(false);
            this.comments.add(comment);
        }
        PostService service = service();
        this.db.statements();

        Post card = service.getPublishedUserPost("writer", 1).get().getItems().stream()
                .filter(p -> p.getId() == 1).findFirst().get();
        assertEquals(5, this.db.statements(), "the five statements of a list page");
        assertEquals(1, card.getCommentCount(), "the seeded approved comment only");

        assertEquals(0, service.getAuthorCounts(3, 0, false).getComments());
        assertEquals(1, this.db.statements());
        assertEquals(0, service.getAuthorCounts(3, 6, false).getComments(), "another member");
        assertEquals(2, service.getAuthorCounts(3, 3, false).getComments(), "their author");
        assertEquals(2, service.getAuthorCounts(3, 1, true).getComments(), "an admin");
        assertEquals(2, service.getAuthorCounts(6, 0, false).getComments());
        assertEquals(3, service.getAuthorCounts(6, 6, false).getComments());
    }

    @Test
    void testListedPostsCarryTheirAuthorCategoryAndOwnTags() throws Exception {
        service().save(post("tagged", "Java", "Kotlin"));

        java.util.List<Post> page = service().getLatestPost(1).get().getItems();

        assertEquals("tagged", page.get(0).getSlug());
        assertEquals("writer", page.get(0).getUserLogin());
        assertEquals("develop", page.get(0).getCategory().getSlug());
        assertEquals(Arrays.asList("Java", "Kotlin"), page.get(0).getTags());
        assertEquals("designer", page.get(1).getUserLogin());
        assertEquals(Arrays.asList("Web design", "Graphic design"), page.get(1).getTags());
        assertEquals(Arrays.asList("Java"), page.get(4).getTags());
    }


    private static List<String> slugs(List<Post> posts) {
        return posts.stream().map(Post::getSlug).collect(Collectors.toList());
    }

    /** A moment a day from now, for a scheduled post */
    private static Timestamp tomorrow() {
        return Timestamp.from(Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void testRelatedPostsShareTheCategoryOrATagLeaveOutHiddenPostsAndCostOneStatement() throws Exception {
        // the seed: post 1 in develop with Java, 2 (slug 599503) in develop, 3 in admin, 4 in design
        Post designJava = post("design-java", "Java");
        designJava.setCategory(this.categories.getBySlug("design").get());
        service().save(designJava);
        Post draft = post("develop-draft", "Java");
        draft.setPublished(false);
        service().save(draft);
        Post scheduled = post("scheduled-java", "Java");
        scheduled.setPublishedAt(tomorrow());
        service().save(scheduled);
        Post unrelated = post("admin-kotlin", "Kotlin");
        unrelated.setCategory(this.categories.getBySlug("admin").get());
        service().save(unrelated);
        PostService service = service();
        this.db.statements();

        List<Post> related = service.getRelated(1);

        assertEquals(1, this.db.statements());
        // design-java by the tag, 599503 by the category; newest first, post 1 itself left out
        assertEquals(Arrays.asList("design-java", "599503"), slugs(related));
        assertEquals("writer", related.get(0).getUserLogin());
        assertEquals("design", related.get(0).getCategory().getSlug());
        // Kotlin is on no other post, so only the seed's post in admin
        assertEquals(Arrays.asList("597959"), slugs(service.getRelated(unrelated.getId())));
    }


    @Test
    void testTheFeedListsPinnedVisiblePostsFirstOnMySql() throws Exception {
        // the seed's posts, newest first: 4 (596679), 3 (597959), 2 (599503), 1
        Post draft = post("pinned-draft");
        draft.setPublished(false);
        service().save(draft);
        Post scheduled = post("pinned-scheduled");
        scheduled.setPublishedAt(tomorrow());
        service().save(scheduled);
        PostService service = service();
        assertTrue(service.setPinned(2, true));
        assertTrue(service.setPinned(draft.getId(), true));
        assertTrue(service.setPinned(scheduled.getId(), true));
        assertFalse(service.setPinned(999, true));

        List<Post> feed = service.getFeed(1).get().getItems();

        assertEquals(Arrays.asList("599503", "596679", "597959"), slugs(feed).subList(0, 3));
        assertEquals(4, feed.size());
        assertTrue(feed.get(0).isPinned());
        assertEquals(4, service.getFeed(1).get().getTotal());
        // the latest posts (and the RSS feed) stay in date order
        assertEquals("596679", service.getLatestPost(1).get().getItems().get(0).getSlug());
    }

    @Test
    void testPinningWritesOnlyTheFlagAndAnEditKeepsIt() throws Exception {
        PostService service = service();
        Post post = service.getBySlug("599503").get();
        assertTrue(service.setPinned(post.getId(), true));
        // an edit loaded before the pin and saved after it keeps the pin: update loads the row again
        post.setTitle("C# and .NET reading list");

        service.update(post);

        Post stored = service.getBySlug("599503").get();
        assertTrue(stored.isPinned());
        assertEquals("C# and .NET reading list", stored.getTitle());
        assertTrue(service.setPinned(post.getId(), false));
        assertFalse(service.getBySlug("599503").get().isPinned());
        assertEquals("C# and .NET reading list", service.getBySlug("599503").get().getTitle());
    }


    @Test
    void testAMonthListsItsVisiblePostsOnMySqlInUtc() throws Exception {
        // the seed publishes 2021-01-07 14:00 (599503), 2021-12-29 19:11 (597959), 2022-01-01 11:43
        // (596679) and 2014-?? (post 1); add one at the first and one at the last second of December 2021
        Post first = post("december-first");
        first.setPublishedAt(Timestamp.from(Instant.parse("2021-12-01T00:00:00Z")));
        service().save(first);
        Post last = post("december-last");
        last.setPublishedAt(Timestamp.from(Instant.parse("2021-12-31T23:59:59Z")));
        service().save(last);
        Post draft = post("december-draft");
        draft.setPublished(false);
        service().save(draft);
        PostService service = service();
        this.db.statements();

        List<Post> december = service.getMonthPost(2021, 12, 1).get().getItems();

        assertEquals(5, this.db.statements(), "the five statements of a list page");
        assertEquals(Arrays.asList("december-last", "597959", "december-first"), slugs(december));
        assertEquals(Arrays.asList("596679"), slugs(service.getMonthPost(2022, 1, 1).get().getItems()));
        assertEquals(0, service.getMonthPost(2021, 11, 1).get().getTotal());
        // December 9999 has no upper bound, which MySQL would refuse as the year 10000
        assertEquals(0, service.getMonthPost(PostService.MAX_YEAR, 12, 1).get().getTotal());
    }

    @Test
    void testAScheduledPostIsInItsMonthOnlyFromItsDate() throws Exception {
        Post scheduled = post("next-month");
        scheduled.setPublishedAt(tomorrow());
        service().save(scheduled);
        int year = tomorrow().toInstant().atZone(ZoneOffset.UTC).getYear();
        int month = tomorrow().toInstant().atZone(ZoneOffset.UTC).getMonthValue();

        assertFalse(slugs(service().getMonthPost(year, month, 1).get().getItems()).contains("next-month"));
    }


    @Test
    void testTheSidebarCountsTheVisiblePostsOnMySqlInThreeStatements() throws Exception {
        // the seed: develop has posts 1 and 2, admin 3, design 4; tags Java (1), C# and .NET (2), Linux,
        // *nix and Software (3), Web design and Graphic design (4); months 2014-07, 2021-01, 2021-12, 2022-01
        service().save(post("more-java", "Java", "Kotlin"));
        Post draft = post("draft-java", "Java");
        draft.setPublished(false);
        service().save(draft);
        Post scheduled = post("scheduled-java", "Java");
        scheduled.setPublishedAt(tomorrow());
        service().save(scheduled);
        PostService service = service();
        this.db.statements();

        Sidebar sidebar = service.getSidebar();

        assertEquals(3, this.db.statements());
        assertEquals(Arrays.asList("develop 3", "admin 1", "design 1"), sidebar.getCategories().stream()
                .map(c -> c.getSlug() + " " + c.getPosts()).collect(Collectors.toList()));
        assertEquals("Разработка", sidebar.getCategories().get(0).titleIn("ru"));
        // Java on posts 1 and more-java; the others on one post each, by title
        assertEquals("Java 2", sidebar.getTags().get(0).getTitle() + " " + sidebar.getTags().get(0).getPosts());
        // the seed's eight linked tags and Kotlin: fewer than SIDEBAR_TAGS, so all of them
        assertEquals(9, sidebar.getTags().size());
        ZonedDateTime now = Instant.now().atZone(ZoneOffset.UTC);
        List<String> months = sidebar.getMonths().stream().map(m -> m.getYear() + "-" + m.getMonth() + " " + m.getPosts())
                .collect(Collectors.toList());
        assertEquals(Arrays.asList(now.getYear() + "-" + now.getMonthValue() + " 1", "2022-1 1", "2021-12 1",
                "2021-1 1", "2014-7 1"), months);
    }

    @Test
    void testTheSitemapCostsFourStatementsAndListsOnlyWhatThePublicSees() throws Exception {
        service().save(post("more-java", "Java", "Kotlin"));
        Post draft = post("draft-java", "Draft only");
        draft.setPublished(false);
        service().save(draft);
        Post scheduled = post("scheduled-java", "Scheduled only");
        scheduled.setPublishedAt(tomorrow());
        service().save(scheduled);
        for (int i = 1; i <= 15; i++) {
            service().save(post("sitemap-" + i, "Tag " + i));
        }
        PostService service = service();
        this.db.statements();

        Sitemap sitemap = service.getSitemap();

        // the posts, and the categories, tags and months with visible posts: one query each
        assertEquals(4, this.db.statements());
        List<String> slugs = sitemap.getPosts().stream().map(SitemapPost::getSlug).collect(Collectors.toList());
        assertEquals(20, slugs.size());
        assertFalse(slugs.contains("draft-java"));
        assertFalse(slugs.contains("scheduled-java"));
        List<String> tags = sitemap.getTags().stream().map(TagCount::getTitle).collect(Collectors.toList());
        assertTrue(tags.contains("Kotlin"));
        assertFalse(tags.contains("Draft only"));
        assertFalse(tags.contains("Scheduled only"));
        assertEquals(Arrays.asList("develop", "admin", "design"),
                sitemap.getCategories().stream().map(Category::getSlug).collect(Collectors.toList()));
        assertEquals(5, sitemap.getMonths().size());
    }

}
