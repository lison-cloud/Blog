package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.MonthCount;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.PostRepositoryException;
import by.bsuir.blog.repository.exception.RepositoryException;

/**
 * The {@code post} table in memory. Its queries filter and order as the SQL in
 * {@code PostRepositoryImpl} does, joining the fake user, category, tag and comment tables it is given.
 */
public final class FakePostRepository
        extends FakeBaseRepository<PostEntity>
        implements PostRepository {

    /** ORDER BY COALESCE(p_publishedAt, p_createdAt) DESC */
    private static final Comparator<PostEntity> NEWEST_FIRST = Comparator.comparing(
            p -> p.getPublishedAt() != null ? p.getPublishedAt() : p.getCreatedAt(), Comparator.reverseOrder());

    /** ORDER BY COALESCE(p_publishedAt, p_createdAt) DESC, p_id DESC */
    private static final Comparator<PostEntity> NEWEST_FIRST_THEN_ID = NEWEST_FIRST
            .thenComparing(PostEntity::getId, Comparator.reverseOrder());

    /** ORDER BY p_pinned DESC, COALESCE(p_publishedAt, p_createdAt) DESC, p_id DESC */
    private static final Comparator<PostEntity> PINNED_FIRST = Comparator
            .comparing(PostEntity::isPinned, Comparator.reverseOrder()).thenComparing(NEWEST_FIRST_THEN_ID);

    private final FakeUserRepository users;
    private final FakeCategoryRepository categories;
    private final FakeTagRepository tags;
    private final FakePostCommentRepository comments;
    /** The bookmarks of PostFilter.savedBy; none until a FakeReactionRepository is built with this fake */
    private FakeReactionRepository reactions = new FakeReactionRepository();

    public FakePostRepository(FakeUserRepository users, FakeCategoryRepository categories, FakeTagRepository tags,
            FakePostCommentRepository comments) {
        this.users = users;
        this.categories = categories;
        this.tags = tags;
        this.comments = comments;
        tags.usedBy(this);
        users.usedBy(this, comments);
        comments.usedBy(users);
        comments.postsAre(this);
        categories.usedBy(this);
    }

    void reactionsAre(FakeReactionRepository reactions) {
        this.reactions = reactions;
    }

    @Override
    protected long idOf(PostEntity row) {
        return row.getId();
    }

    @Override
    protected void setId(PostEntity row, long id) {
        row.setId(id);
    }

    /** Like the unique keys on p_title and p_slug, which compare without case */
    @Override
    public long add(PostEntity post) throws RepositoryException {
        checkTitleAndSlugFree(post);
        return super.add(post);
    }

    @Override
    public void update(PostEntity post) throws RepositoryException {
        checkTitleAndSlugFree(post);
        super.update(post);
    }

    private void checkTitleAndSlugFree(PostEntity post) throws DuplicateKeyException {
        if (first(p -> p.getId() != post.getId() && p.getTitle().equalsIgnoreCase(post.getTitle())).isPresent()) {
            throw new DuplicateKeyException("Duplicate entry '" + post.getTitle() + "' for key 'post.p_title'");
        }
        if (first(p -> p.getId() != post.getId() && p.getSlug().equalsIgnoreCase(post.getSlug())).isPresent()) {
            throw new DuplicateKeyException("Duplicate entry '" + post.getSlug() + "' for key 'post.p_slug'");
        }
    }

    @Override
    public Optional<PostEntity> getByTitle(String title) throws PostRepositoryException {
        // utf8mb4_unicode_ci compares without case
        return first(p -> p.getTitle().equalsIgnoreCase(title));
    }

    @Override
    public Optional<PostEntity> getBySlug(String slug) throws PostRepositoryException {
        return first(p -> p.getSlug().equalsIgnoreCase(slug));
    }

    /** Counts the calls of {@link #getPostWithUserComment}, for tests of how many queries the Comments tab costs */
    public int commentedQueries;

    /** Each post the user commented on once, newest first, as the real query's IN subquery gives them */
    @Override
    public List<PostRow> getPostWithUserComment(long userId) throws PostRepositoryException {
        this.commentedQueries++;
        List<Long> commented = this.comments.rows().stream().filter(c -> c.getUserId() == userId)
                .map(PostCommentEntity::getPostId).collect(Collectors.toList());
        return where(p -> commented.contains(p.getId())).stream().sorted(NEWEST_FIRST_THEN_ID).map(this::row)
                .collect(Collectors.toList());
    }

    @Override
    public List<PostEntity> getByUserId(Object userId) throws PostRepositoryException {
        long user = ((Number) userId).longValue();
        return where(p -> p.getUserId() == user).stream().sorted(NEWEST_FIRST).collect(Collectors.toList());
    }

    /** Counts the calls of {@link #getPage} and {@link #count}, for tests of how many queries a page costs */
    public int pageQueries;
    public int countQueries;

    @Override
    public List<PostRow> getPage(PostFilter filter, long offset, int limit) throws PostRepositoryException {
        this.pageQueries++;
        Comparator<PostEntity> order = filter.isPinnedFirst() ? PINNED_FIRST : NEWEST_FIRST_THEN_ID;
        if (filter.getSavedBy() > 0) {
            // ORDER BY b_createdAt DESC, p_id DESC
            Map<Long, Timestamp> saved = new HashMap<>();
            this.reactions.bookmarks().stream().filter(b -> b.userId == filter.getSavedBy())
                    .forEach(b -> saved.put(b.postId, b.at));
            order = Comparator.<PostEntity, Timestamp>comparing(p -> saved.get(p.getId()), Comparator.reverseOrder())
                    .thenComparing(PostEntity::getId, Comparator.reverseOrder());
        }
        return matching(filter).stream().sorted(order).skip(offset).limit(limit).map(this::row)
                .collect(Collectors.toList());
    }

    /** Counts the calls of {@link #getMonthCounts} */
    public int monthQueries;

    /** As GROUP BY YEAR(p_publishedAt), MONTH(p_publishedAt) over the visible posts, newest first */
    @Override
    public List<MonthCount> getMonthCounts(Timestamp liveAt) throws PostRepositoryException {
        this.monthQueries++;
        Map<YearMonth, Long> counts = new TreeMap<>(Comparator.reverseOrder());
        for (PostEntity post : where(p -> p.isPublished() && !p.getPublishedAt().after(liveAt))) {
            // the stored DATETIME is UTC
            LocalDateTime at = post.getPublishedAt().toInstant().atOffset(ZoneOffset.UTC).toLocalDateTime();
            counts.merge(YearMonth.from(at), 1L, Long::sum);
        }
        List<MonthCount> months = new ArrayList<>();
        counts.forEach((month, posts) -> {
            MonthCount count = new MonthCount();
            count.setYear(month.getYear());
            count.setMonth(month.getMonthValue());
            count.setPosts(posts);
            months.add(count);
        });
        return months;
    }

    /** Counts the calls of {@link #getSitemapPosts} */
    public int sitemapQueries;

    /** As the query: the visible posts, the later of their publication and update first, at most limit */
    @Override
    public List<SitemapPost> getSitemapPosts(Timestamp liveAt, int limit) throws PostRepositoryException {
        this.sitemapQueries++;
        List<SitemapPost> posts = new ArrayList<>();
        for (PostEntity post : where(p -> p.isPublished() && !p.getPublishedAt().after(liveAt))) {
            Timestamp modified = post.getUpdatedAt() != null && post.getUpdatedAt().after(post.getPublishedAt())
                    ? post.getUpdatedAt()
                    : post.getPublishedAt();
            posts.add(new SitemapPost(post.getSlug(), modified));
        }
        posts.sort(Comparator.comparing(SitemapPost::getLastModified).reversed());
        return posts.subList(0, Math.min(limit, posts.size()));
    }

    /** Counts the calls of {@link #updatePinned} */
    public int pinnedUpdates;

    /** Like UPDATE post SET p_pinned = ? WHERE p_id = ?: only the stored row's flag changes */
    @Override
    public void updatePinned(PostEntity post) throws PostRepositoryException {
        this.pinnedUpdates++;
        first(p -> p.getId() == post.getId()).ifPresent(p -> p.setPinned(post.isPinned()));
    }

    /** Counts the calls of {@link #countByAuthor} */
    public int authorQueries;

    /**
     * As the two COUNT subqueries: the user's posts, and their comments on posts, that pass the
     * filters' visibility; waiting comments only if asked
     */
    @Override
    public AuthorCounts countByAuthor(long userId, PostFilter posts, PostFilter commentedPosts,
            boolean waitingComments) throws PostRepositoryException {
        this.authorQueries++;
        long postCount = visible(posts).stream().filter(p -> p.getUserId() == userId).count();
        List<Long> open = visible(commentedPosts).stream().map(PostEntity::getId).collect(Collectors.toList());
        long commentCount = this.comments.rows().stream()
                .filter(c -> c.getUserId() == userId && open.contains(c.getPostId()))
                .filter(c -> waitingComments || c.isApproved()).count();
        return new AuthorCounts(postCount, commentCount);
    }

    /** The posts that pass the filter's visibility alone, as PostRepositoryImpl.visibility */
    private List<PostEntity> visible(PostFilter filter) {
        if (filter.getLiveAt() == null) {
            return where(p -> true);
        }
        return where(p -> (p.isPublished() && !p.getPublishedAt().after(filter.getLiveAt()))
                || p.getUserId() == filter.getOwnerId());
    }

    @Override
    public long count(PostFilter filter) throws PostRepositoryException {
        this.countQueries++;
        return matching(filter).size();
    }

    /** The WHERE clause of PostRepositoryImpl.getPage, joining the fake user, category and tag tables */
    private List<PostEntity> matching(PostFilter filter) {
        Predicate<PostEntity> condition = p -> true;
        if (filter.getLiveAt() != null) {
            // p_published = 1 AND p_publishedAt <= ?, or the owner's
            condition = condition.and(p -> (p.isPublished() && !p.getPublishedAt().after(filter.getLiveAt()))
                    || p.getUserId() == filter.getOwnerId());
        }
        if (filter.getAuthorLogin() != null) {
            condition = condition.and(p -> loginOf(p).equalsIgnoreCase(filter.getAuthorLogin()));
        }
        if (filter.getCategorySlug() != null) {
            condition = condition.and(p -> categoryOf(p).getSlug().equalsIgnoreCase(filter.getCategorySlug()));
        }
        if (filter.getTagTitle() != null) {
            List<Long> tagged = this.tags.postIdsTagged(filter.getTagTitle());
            condition = condition.and(p -> tagged.contains(p.getId()));
        }
        if (filter.getText() != null) {
            // LIKE '%text%' under utf8mb4_unicode_ci: a substring, ignoring case
            String text = filter.getText().toLowerCase(Locale.ROOT);
            condition = condition.and(p -> p.getTitle().toLowerCase(Locale.ROOT).contains(text)
                    || (p.getContent() != null && p.getContent().toLowerCase(Locale.ROOT).contains(text)));
        }
        if (filter.getSavedBy() > 0) {
            // JOIN bookmark ON b_p_id = p_id AND b_u_id = ?
            List<Long> saved = this.reactions.bookmarks().stream().filter(b -> b.userId == filter.getSavedBy())
                    .map(b -> b.postId).collect(Collectors.toList());
            condition = condition.and(p -> saved.contains(p.getId()));
        }
        if (filter.getLanguage() != null) {
            condition = condition.and(p -> p.getLanguage().equals(filter.getLanguage()));
        }
        if (filter.getPublishedFrom() != null) {
            condition = condition.and(p -> p.getPublishedAt() != null && !p.getPublishedAt().before(filter.getPublishedFrom()));
        }
        if (filter.getPublishedBefore() != null) {
            condition = condition.and(p -> p.getPublishedAt() != null && p.getPublishedAt().before(filter.getPublishedBefore()));
        }
        if (filter.getRelatedTo() > 0) {
            // p_id <> ? AND (the same category OR a shared tag)
            long id = filter.getRelatedTo();
            Optional<PostEntity> post = first(p -> p.getId() == id);
            Set<String> ownTags = this.tags.titlesOf(id);
            condition = condition.and(p -> p.getId() != id && post.isPresent()
                    && (p.getCategoryId() == post.get().getCategoryId()
                            || this.tags.titlesOf(p.getId()).stream().anyMatch(ownTags::contains)));
        }
        return where(condition);
    }

    private String loginOf(PostEntity post) {
        return this.users.rows().stream().filter(u -> u.getId() == post.getUserId()).findFirst()
                .orElseThrow(() -> new IllegalStateException("no user " + post.getUserId())).getLogin();
    }

    private Category categoryOf(PostEntity post) {
        return this.categories.rows().stream().filter(c -> c.getId() == post.getCategoryId()).findFirst()
                .orElseThrow(() -> new IllegalStateException("no category " + post.getCategoryId()));
    }

    /** The post as the join reads it, with its content cut to LIST_CONTENT_LENGTH */
    private PostRow row(PostEntity post) {
        PostRow row = new PostRow();
        row.setId(post.getId());
        row.setUserId(post.getUserId());
        row.setCategoryId(post.getCategoryId());
        row.setTitle(post.getTitle());
        row.setSlug(post.getSlug());
        row.setPublished(post.isPublished());
        row.setPinned(post.isPinned());
        row.setWordCount(post.getWordCount());
        row.setLanguage(post.getLanguage());
        String content = post.getContent();
        row.setContent(content == null || content.length() <= LIST_CONTENT_LENGTH ? content
                : content.substring(0, LIST_CONTENT_LENGTH));
        row.setCreatedAt(post.getCreatedAt());
        row.setUpdatedAt(post.getUpdatedAt());
        row.setPublishedAt(post.getPublishedAt());
        row.setUserLogin(loginOf(post));
        Category category = categoryOf(post);
        row.setCategoryTitleEn(category.getTitleEn());
        row.setCategoryTitleRu(category.getTitleRu());
        row.setCategorySlug(category.getSlug());
        return row;
    }

}
