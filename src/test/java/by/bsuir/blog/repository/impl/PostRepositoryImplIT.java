package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.PostFilter;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.TagRepository;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.util.ReadingTime;

/**
 * {@link PostRepositoryImpl} on MySQL. The seed has four published posts, one per author:
 * 1 (writer, develop, 2014), 2 (alexey, develop, 2021-01), 3 (fushiguro, admin, 2021-12) and
 * 4 (designer, design, 2022), with tags and comments.
 */
class PostRepositoryImplIT {

    /** The time the filters take as now: after every seeded and added post, unless a test says otherwise */
    private static final Timestamp NOW = Timestamp.valueOf("2027-01-01 00:00:00");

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

    private static List<Long> ids(List<? extends PostEntity> posts) {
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

    /** seed-dev.sql stores the word counts that PostService.save would have computed */
    @Test
    void testTheSeedsWordCountsAreThoseOfTheTexts() throws Exception {
        List<PostEntity> seeded = new ArrayList<>();
        for (long id = 1; id <= 4; id++) {
            seeded.add(this.posts.find(id).get());
        }
        for (PostEntity post : seeded) {
            assertTrue(post.getWordCount() > 0, post.getSlug());
            assertEquals(ReadingTime.words(post.getContent()), post.getWordCount(), post.getSlug());
        }
    }

    /** seed-dev.sql gives each seeded post the language it is written in (S9) */
    @Test
    void testTheSeedsLanguagesAreThoseOfTheTexts() throws Exception {
        List<String> languages = new ArrayList<>();
        for (long id = 1; id <= 4; id++) {
            languages.add(this.posts.find(id).get().getLanguage());
        }
        assertEquals(Arrays.asList("ru", "en", "en", "ru"), languages);
    }

    /** A post's language is stored and read back, by find and in a list row */
    @Test
    void testTheLanguageIsStoredAndReadInListRows() throws Exception {
        PostEntity post = post("russian", true, "2026-01-01 10:00:00", "2026-01-01 10:00:00");
        post.setLanguage("ru");
        long id = this.posts.add(post);
        assertEquals("ru", this.posts.find(id).get().getLanguage());
        assertEquals("ru", this.posts.getPage(PostFilter.published(NOW).withAuthor("writer"), 0, 1).get(0).getLanguage());
    }

    /** The language filter is a parameter of the count and the page alike (S9) */
    @Test
    void testTheLanguageFilterLimitsTheCountAndThePage() throws Exception {
        assertEquals(2, this.posts.count(PostFilter.published(NOW).withLanguage("ru")));
        assertEquals(2, this.posts.count(PostFilter.published(NOW).withLanguage("en")));
        assertEquals(Arrays.asList(4L, 1L), ids(this.posts.getPage(PostFilter.published(NOW).withLanguage("ru"), 0, 10)));
        assertEquals(Arrays.asList(3L), ids(this.posts.getPage(PostFilter.published(NOW).withLanguage("en").withCategory("admin"), 0, 10)));
        assertEquals(1, this.posts.count(PostFilter.published(NOW).withLanguage("ru").withText("Японский")));
    }

    /** A member's saved posts: theirs only, newest saved first, counted and paged alike (S14) */
    @Test
    void testTheSavedPostsOfAMemberNewestSavedFirst() throws Exception {
        ReactionRepositoryImpl reactions = new ReactionRepositoryImpl(this.db.entityManager(), this.db.metadata());
        reactions.addBookmark(2, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        reactions.addBookmark(4, 6, Timestamp.valueOf("2026-12-03 10:00:00"));
        reactions.addBookmark(1, 6, Timestamp.valueOf("2026-12-02 10:00:00"));
        reactions.addBookmark(3, 2, Timestamp.valueOf("2026-12-02 10:00:00"));
        PostFilter saved = PostFilter.published(NOW).withOwner(6).savedBy(6);

        assertEquals(3, this.posts.count(saved));
        assertEquals(Arrays.asList(4L, 1L, 2L), ids(this.posts.getPage(saved, 0, 10)));
        assertEquals(Arrays.asList(1L), ids(this.posts.getPage(saved, 1, 1)));
        assertEquals(Arrays.asList(4L, 1L), ids(this.posts.getPage(saved.withLanguage("ru"), 0, 10)));
        assertEquals(Arrays.asList(3L), ids(this.posts.getPage(PostFilter.published(NOW).withOwner(2).savedBy(2), 0, 10)));
        // a post taken back to a draft is left out of another member's list
        this.db.execute("UPDATE blog.post SET p_published = 0, p_publishedAt = NULL WHERE p_id = 4");
        assertEquals(Arrays.asList(1L, 2L), ids(this.posts.getPage(saved, 0, 10)));
        assertEquals(2, this.posts.count(saved));
    }

    /** A list row carries the stored count, though its content is cut */
    @Test
    void testListRowsCarryTheWordCount() throws Exception {
        PostEntity post = post("counted", true, "2026-01-01 10:00:00", "2026-01-01 10:00:00");
        post.setWordCount(1234);
        this.posts.add(post);
        PostRow row = this.posts.getPage(PostFilter.published(NOW).withAuthor("writer"), 0, 1).get(0);
        assertEquals("counted", row.getSlug());
        assertEquals(1234, row.getWordCount());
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
    void testSlugAndTitleAreComparedWithoutCase() throws Exception {
        // what FakePostRepository imitates (review H8)
        long id = this.posts.getBySlug("599503").get().getId();
        assertEquals(id, this.posts.getByTitle("THE MOST INTERESTING C# / .NET BLOGS AND WEBSITES").get().getId());
        PostEntity sameTitle = post("other", false, "2026-11-01 10:00:00", null);
        sameTitle.setTitle("the most interesting c# / .net blogs and websites");
        PostEntity sameSlug = post("other", false, "2026-11-01 10:00:00", null);
        sameSlug.setSlug("BUY-NOW");
        PostEntity buyNow = post("buy-now", false, "2026-11-01 10:00:00", null);

        assertThrows(DuplicateKeyException.class, () -> this.posts.add(sameTitle));
        this.posts.add(buyNow);
        assertThrows(DuplicateKeyException.class, () -> this.posts.add(sameSlug));
    }

    @Test
    void testGetByTitleFindsPost() throws Exception {
        assertEquals(4, this.posts.getByTitle("Японский дизайн — больше, чем минимализм").get().getId());
    }

    /** The ids of the first page of 100 posts that pass the filter */
    private List<Long> page(PostFilter filter) throws Exception {
        return ids(this.posts.getPage(filter, 0, 100));
    }

    @Test
    void testPublishedPostsArePublishedOnlyNewestFirst() throws Exception {
        this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));

        assertEquals(Arrays.asList(4L, 3L, 2L, 1L), page(PostFilter.published(NOW)));
        assertEquals(4, this.posts.count(PostFilter.published(NOW)));
    }

    @Test
    void testPageRowsCarryAuthorAndCategory() throws Exception {
        PostRow row = this.posts.getPage(PostFilter.published(NOW), 0, 1).get(0);

        assertEquals(4, row.getId());
        assertEquals("designer", row.getUserLogin());
        assertEquals(3, row.getCategoryId());
        assertEquals("Design", row.getCategoryTitleEn());
        assertEquals("Дизайн", row.getCategoryTitleRu());
        assertEquals("design", row.getCategorySlug());
        assertEquals("Японский дизайн — больше, чем минимализм", row.getTitle());
        assertEquals(Timestamp.valueOf("2022-01-01 11:43:00"), row.getPublishedAt());
    }

    @Test
    void testPageRowsHoldTheStartOfALongBody() throws Exception {
        PostEntity longPost = post("long", true, "2026-10-01 10:00:00", "2026-10-02 10:00:00");
        StringBuilder body = new StringBuilder();
        while (body.length() < 3 * PostRepository.LIST_CONTENT_LENGTH) {
            body.append("Ж long body ");
        }
        longPost.setContent(body.toString());
        this.posts.add(longPost);

        String content = this.posts.getPage(PostFilter.published(NOW), 0, 1).get(0).getContent();

        assertEquals(body.substring(0, PostRepository.LIST_CONTENT_LENGTH), content);
    }

    @Test
    void testPagesSplitThePostsWithoutRepeatsOrGaps() throws Exception {
        for (int i = 1; i <= 21; i++) {
            // three posts per date, so that the order of equal dates matters
            String date = String.format("2026-10-%02d 10:00:00", 1 + (i - 1) / 3);
            this.posts.add(post("p" + i, true, date, date));
        }
        PostFilter filter = PostFilter.published(NOW);

        List<Long> all = new ArrayList<>();
        for (int offset = 0; offset < 25; offset += 10) {
            List<PostRow> rows = this.posts.getPage(filter, offset, 10);
            assertEquals(offset < 20 ? 10 : 5, rows.size());
            all.addAll(ids(rows));
        }

        assertEquals(25, this.posts.count(filter));
        assertEquals(25, all.stream().distinct().count());
        // newest first, and among equal dates the higher id first
        List<Long> sorted = new ArrayList<>(all.subList(0, 21));
        sorted.sort((a, b) -> Long.compare(b, a));
        assertEquals(sorted, all.subList(0, 21));
        assertEquals(Arrays.asList(4L, 3L, 2L, 1L), all.subList(21, 25));
        assertTrue(this.posts.getPage(filter, 25, 10).isEmpty());
    }

    @Test
    void testTagFilterListsThePublishedPostsWithThatTag() throws Exception {
        long draft = this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));
        long linux = this.tags.getByTitle("Linux").get().getId();
        this.tags.addPostTag(linux, draft);

        assertEquals(Arrays.asList(3L), page(PostFilter.published(NOW).withTag("Linux")));
        assertEquals(Arrays.asList(3L), page(PostFilter.published(NOW).withTag("linux")));
        assertEquals(Arrays.asList(2L), page(PostFilter.published(NOW).withTag(".NET")));
        assertTrue(page(PostFilter.published(NOW).withTag("No such tag")).isEmpty());
        assertEquals(1, this.posts.count(PostFilter.published(NOW).withTag("Linux")));
        assertEquals(2, this.posts.count(PostFilter.any().withTag("Linux")));
    }

    @Test
    void testCategoryFilterListsPublishedPostsNewestFirst() throws Exception {
        this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));

        assertEquals(Arrays.asList(2L, 1L), page(PostFilter.published(NOW).withCategory("develop")));
        assertEquals(Arrays.asList(4L), page(PostFilter.published(NOW).withCategory("design")));
        assertTrue(page(PostFilter.published(NOW).withCategory("no-such-category")).isEmpty());
        assertEquals(0, this.posts.count(PostFilter.published(NOW).withCategory("no-such-category")));
    }

    @Test
    void testAuthorFilterIncludesDraftsOnlyWhenAsked() throws Exception {
        long draft = this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));
        long newer = this.posts.add(post("newer", true, "2026-10-01 10:00:00", "2026-10-02 10:00:00"));

        assertEquals(Arrays.asList(draft, newer, 1L), page(PostFilter.any().withAuthor("writer")));
        assertEquals(Arrays.asList(newer, 1L), page(PostFilter.published(NOW).withAuthor("writer")));
        assertEquals(Arrays.asList(draft, newer, 1L), page(PostFilter.published(NOW).withOwner(2).withAuthor("writer")));
        assertTrue(page(PostFilter.any().withAuthor("Andrey2008")).isEmpty());
        assertEquals(Arrays.asList(draft, newer, 1L), ids(this.posts.getByUserId(2)));
    }

    @Test
    void testOwnerSeesTheirOwnDraftsButNoOneElses() throws Exception {
        long draft = this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));

        assertEquals(Arrays.asList(draft, 4L, 3L, 2L, 1L), page(PostFilter.published(NOW).withOwner(2)));
        assertEquals(Arrays.asList(4L, 3L, 2L, 1L), page(PostFilter.published(NOW).withOwner(3)));
    }

    @Test
    void testAScheduledPostIsHiddenUntilItsDateExceptFromItsOwner() throws Exception {
        long later = this.posts.add(post("later", true, "2026-12-01 10:00:00", "2027-02-01 09:00:00"));
        long linux = this.tags.getByTitle("Linux").get().getId();
        this.tags.addPostTag(linux, later);

        assertEquals(Arrays.asList(4L, 3L, 2L, 1L), page(PostFilter.published(NOW)));
        assertEquals(4, this.posts.count(PostFilter.published(NOW)));
        assertEquals(Arrays.asList(3L), page(PostFilter.published(NOW).withTag("Linux")));
        assertEquals(Arrays.asList(1L), page(PostFilter.published(NOW).withAuthor("writer")));
        assertEquals(Arrays.asList(later, 4L, 3L, 2L, 1L), page(PostFilter.published(NOW).withOwner(2)));
        assertEquals(Arrays.asList(later, 1L), page(PostFilter.any().withAuthor("writer")));

        // visible from its publication date on, to the second
        assertEquals(Arrays.asList(4L, 3L, 2L, 1L),
                page(PostFilter.published(Timestamp.valueOf("2027-02-01 08:59:59"))));
        assertEquals(Arrays.asList(later, 4L, 3L, 2L, 1L),
                page(PostFilter.published(Timestamp.valueOf("2027-02-01 09:00:00"))));
        assertEquals(Arrays.asList(later, 3L),
                page(PostFilter.published(Timestamp.valueOf("2027-02-01 09:00:00")).withTag("Linux")));
    }

    /** A published post by writer with this title and content, dated 2026-10-01 */
    private long published(String title, String content) throws Exception {
        PostEntity post = post(title.replaceAll("[^a-z0-9]", "-") + title.hashCode(), true, "2026-10-01 10:00:00",
                "2026-10-01 10:00:00");
        post.setTitle(title);
        post.setContent(content);
        return this.posts.add(post);
    }

    @Test
    void testTextFilterMatchesTitleOrBodyIgnoringCase() throws Exception {
        assertEquals(Arrays.asList(2L), page(PostFilter.published(NOW).withText("c# / .net BLOGS")));
        assertEquals(Arrays.asList(3L), page(PostFilter.published(NOW).withText("DUAL-BOOT")));
        // Cyrillic ignores case too, in the title and in the body
        assertEquals(Arrays.asList(4L), page(PostFilter.published(NOW).withText("японский")));
        assertEquals(Arrays.asList(1L), page(PostFilter.published(NOW).withText("СЕКРЕТ")));
        assertEquals(1, this.posts.count(PostFilter.published(NOW).withText("java")));
        assertTrue(page(PostFilter.published(NOW).withText("no such words")).isEmpty());
    }

    @Test
    void testTextFilterMatchesWildcardsAndBackslashesLiterally() throws Exception {
        long percent = published("Discount 100% off", "plain");
        long underscore = published("snake_case names", "plain");
        long backslash = published("Windows paths", "C:\\temp\\new");
        long quotes = published("Quotes", "it's \"quoted\" text");
        published("Discount 1000 off", "snakeXcase C:temp");

        assertEquals(Arrays.asList(percent), page(PostFilter.published(NOW).withText("100%")));
        assertEquals(Arrays.asList(underscore), page(PostFilter.published(NOW).withText("snake_case")));
        assertEquals(Arrays.asList(backslash), page(PostFilter.published(NOW).withText("C:\\temp")));
        assertEquals(Arrays.asList(backslash), page(PostFilter.published(NOW).withText("\\new")));
        // the first seed post holds a backslash too (an escaped Markdown asterisk)
        assertEquals(Arrays.asList(backslash, 1L), page(PostFilter.published(NOW).withText("\\")));
        assertEquals(Arrays.asList(quotes), page(PostFilter.published(NOW).withText("it's \"quoted\"")));
        // a lone wildcard matches only itself
        assertEquals(Arrays.asList(percent), page(PostFilter.published(NOW).withText("%")));
        assertEquals(Arrays.asList(underscore), page(PostFilter.published(NOW).withText("_")));
    }

    @Test
    void testTextFilterLeavesOutDraftsAndScheduledPostsExceptTheOwners() throws Exception {
        long draft = this.posts.add(post("pools-draft", false, "2026-11-01 10:00:00", null));
        long later = this.posts.add(post("pools-later", true, "2026-11-01 10:00:00", "2027-02-01 09:00:00"));
        long now = this.posts.add(post("pools-now", true, "2026-10-01 10:00:00", "2026-10-02 10:00:00"));

        assertEquals(Arrays.asList(now), page(PostFilter.published(NOW).withText("pools")));
        assertEquals(Arrays.asList(later, draft, now), page(PostFilter.published(NOW).withOwner(2).withText("pools")));
        assertEquals(Arrays.asList(now), page(PostFilter.published(NOW).withOwner(3).withText("pools")));
    }

    @Test
    void testTagsOfSeveralPostsComeInOneListByPostAndTag() throws Exception {
        List<PostTagRow> rows = this.tags.getByPostIds(Arrays.asList(3L, 2L, 1L));

        assertEquals(Arrays.asList("1 Java", "2 C#", "2 .NET", "3 Linux", "3 *nix", "3 Software"),
                rows.stream().map(r -> r.getPostId() + " " + r.getTagTitle()).collect(Collectors.toList()));
        assertTrue(this.tags.getByPostIds(Arrays.<Long>asList()).isEmpty());
        assertTrue(this.tags.getByPostIds(Arrays.asList(99L)).isEmpty());
    }

    @Test
    void testGetPostWithUserCommentListsEachCommentedPostOnceNewestFirst() throws Exception {
        PostCommentEntity again = new PostCommentEntity();
        again.setPostId(1);
        again.setUserId(6); // Andrey2008
        again.setText("Still cool");
        again.setPublishedAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()).add(again);

        assertEquals(Arrays.asList(3L, 1L), ids(this.posts.getPostWithUserComment(6)));
        assertEquals(Arrays.asList(4L), ids(this.posts.getPostWithUserComment(2)));
        assertTrue(this.posts.getPostWithUserComment(3).isEmpty());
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

    @Test
    void testTheSitemapPostsAreTheVisibleOnesByTheirLastChange() throws Exception {
        this.posts.add(post("draft", false, "2026-11-01 10:00:00", null));
        this.posts.add(post("scheduled", true, "2026-11-01 10:00:00", "2027-06-01 10:00:00"));
        // edited after publication: changed last at its update
        PostEntity edited = this.posts.find(1).get();
        edited.setUpdatedAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        this.posts.update(edited);
        // edited before publication: changed last at its publication
        PostEntity early = post("early-edit", true, "2026-10-01 10:00:00", "2026-10-10 10:00:00");
        early.setUpdatedAt(Timestamp.valueOf("2026-10-05 10:00:00"));
        this.posts.add(early);
        this.db.statements();

        List<SitemapPost> sitemap = this.posts.getSitemapPosts(NOW, 100);

        assertEquals(1, this.db.statements());
        assertEquals(Arrays.asList(this.posts.find(1).get().getSlug(), "early-edit", this.posts.find(4).get().getSlug(),
                this.posts.find(3).get().getSlug(), this.posts.find(2).get().getSlug()),
                sitemap.stream().map(SitemapPost::getSlug).collect(Collectors.toList()));
        assertEquals(Timestamp.valueOf("2026-11-20 10:00:00"), sitemap.get(0).getLastModified());
        assertEquals(Timestamp.valueOf("2026-10-10 10:00:00"), sitemap.get(1).getLastModified());
        assertEquals(Timestamp.valueOf("2022-01-01 11:43:00"), sitemap.get(2).getLastModified());
        // the limit, and the scheduled post at its date
        assertEquals(2, this.posts.getSitemapPosts(NOW, 2).size());
        assertEquals("scheduled", this.posts.getSitemapPosts(Timestamp.valueOf("2027-06-01 10:00:00"), 1).get(0).getSlug());
    }

}
