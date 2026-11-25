package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.exception.PostRepositoryException;

/**
 * The {@code post} table in memory. Its queries filter and order as the SQL in
 * {@code PostRepositoryImpl} does, joining the fake category, tag and comment tables it is given.
 */
public final class FakePostRepository
        extends FakeBaseRepository<PostEntity>
        implements PostRepository {

    /** ORDER BY p_publishedAt DESC; MySQL sorts NULL last in descending order */
    private static final Comparator<PostEntity> NEWEST_PUBLISHED_FIRST = Comparator
            .comparing(PostEntity::getPublishedAt, Comparator.nullsLast(Comparator.<Timestamp>reverseOrder()));

    /** ORDER BY COALESCE(p_publishedAt, p_createdAt) DESC */
    private static final Comparator<PostEntity> NEWEST_FIRST = Comparator.comparing(
            p -> p.getPublishedAt() != null ? p.getPublishedAt() : p.getCreatedAt(), Comparator.reverseOrder());

    private final FakeCategoryRepository categories;
    private final FakeTagRepository tags;
    private final FakePostCommentRepository comments;

    public FakePostRepository(FakeCategoryRepository categories, FakeTagRepository tags,
            FakePostCommentRepository comments) {
        this.categories = categories;
        this.tags = tags;
        this.comments = comments;
    }

    @Override
    protected long idOf(PostEntity row) {
        return row.getId();
    }

    @Override
    protected void setId(PostEntity row, long id) {
        row.setId(id);
    }

    private List<PostEntity> published(Predicate<PostEntity> condition, Comparator<PostEntity> order) {
        return where(condition.and(PostEntity::isPublished)).stream().sorted(order).collect(Collectors.toList());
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

    @Override
    public List<PostEntity> getLatestPost() throws PostRepositoryException {
        return published(p -> true, NEWEST_PUBLISHED_FIRST);
    }

    /** Each post the user commented on once, newest first, as the real query's IN subquery gives them */
    @Override
    public List<PostEntity> getPostWithUserComment(String login) throws PostRepositoryException {
        List<Long> commented = this.comments.rows().stream().filter(c -> c.getUserLogin().equals(login))
                .map(PostCommentEntity::getPostId).collect(Collectors.toList());
        return where(p -> commented.contains(p.getId())).stream().sorted(NEWEST_FIRST).collect(Collectors.toList());
    }

    @Override
    public List<PostEntity> getByTag(String tag) throws PostRepositoryException {
        List<Long> tagged = this.tags.postIdsTagged(tag);
        return published(p -> tagged.contains(p.getId()), NEWEST_PUBLISHED_FIRST);
    }

    @Override
    public List<PostEntity> getByUserId(Object userId) throws PostRepositoryException {
        long user = ((Number) userId).longValue();
        return where(p -> p.getUserId() == user).stream().sorted(NEWEST_FIRST).collect(Collectors.toList());
    }

    @Override
    public List<PostEntity> getPublishedByUserId(Object userId) throws PostRepositoryException {
        long user = ((Number) userId).longValue();
        return published(p -> p.getUserId() == user, NEWEST_PUBLISHED_FIRST);
    }

    @Override
    public List<PostEntity> getByCategorySlug(String categorySlug) throws PostRepositoryException {
        List<Long> categoryIds = this.categories.rows().stream().filter(c -> c.getSlug().equalsIgnoreCase(categorySlug))
                .map(Category::getId).collect(Collectors.toList());
        return published(p -> categoryIds.contains(p.getCategoryId()), NEWEST_PUBLISHED_FIRST);
    }

}
