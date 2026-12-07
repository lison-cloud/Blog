package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import by.bsuir.blog.entities.CommentCountRow;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostCommentRow;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;

/**
 * The {@code post_comment} table in memory; like the real queries, it lists comments oldest first, then
 * by id, each with its author's login joined from the fake user table (set by the
 * {@link FakePostRepository} built on this; without one the login is null)
 */
public final class FakePostCommentRepository
        extends FakeBaseRepository<PostCommentEntity>
        implements PostCommentRepository {

    private FakeUserRepository users;

    void usedBy(FakeUserRepository users) {
        this.users = users;
    }

    @Override
    protected long idOf(PostCommentEntity row) {
        return row.getId();
    }

    @Override
    protected void setId(PostCommentEntity row, long id) {
        row.setId(id);
    }

    /** ORDER BY pc_publishedAt, pc_id */
    private static final Comparator<PostCommentEntity> OLDEST_FIRST = Comparator
            .comparing(PostCommentEntity::getPublishedAt, Comparator.nullsFirst(Comparator.<Timestamp>naturalOrder())).thenComparing(PostCommentEntity::getId);

    @Override
    protected List<PostCommentEntity> where(Predicate<PostCommentEntity> condition) {
        return super.where(condition).stream().sorted(OLDEST_FIRST).collect(Collectors.toList());
    }

    private List<PostCommentRow> rowsWhere(Predicate<PostCommentEntity> condition) {
        return where(condition).stream().map(this::row).collect(Collectors.toList());
    }

    @Override
    public List<PostCommentRow> getByUserId(long userId) throws PostCommentRepositoryException {
        return rowsWhere(c -> c.getUserId() == userId);
    }

    @Override
    public List<PostCommentRow> getByPostId(Object postId) throws PostCommentRepositoryException {
        long post = ((Number) postId).longValue();
        return rowsWhere(c -> c.getPostId() == post);
    }

    @Override
    public Optional<PostCommentRow> getRow(long commentId) throws PostCommentRepositoryException {
        return rowsWhere(c -> c.getId() == commentId).stream().findFirst();
    }

    /** Counts the calls of {@link #countByPostIds}, for tests of how many queries a page costs */
    public int countQueries;

    /** As the GROUP BY counts: a pair for each post with comments, none for a post without */
    @Override
    public List<CommentCountRow> countByPostIds(Collection<Long> postIds) throws PostCommentRepositoryException {
        if (postIds.isEmpty()) {
            return new ArrayList<>();
        }
        this.countQueries++;
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (PostCommentEntity comment : rows()) {
            if (postIds.contains(comment.getPostId())) {
                counts.merge(comment.getPostId(), 1L, Long::sum);
            }
        }
        List<CommentCountRow> result = new ArrayList<>();
        counts.forEach((postId, total) -> {
            CommentCountRow row = new CommentCountRow();
            row.setPostId(postId);
            row.setTotal(total);
            result.add(row);
        });
        return result;
    }

    @Override
    public void removeByPostId(Object postId) throws PostCommentRepositoryException {
        long post = ((Number) postId).longValue();
        rows().stream().filter(c -> c.getPostId() == post).forEach(c -> delete(c.getId()));
    }

    /** The comment as the join reads it: a copy, with its author's current login */
    private PostCommentRow row(PostCommentEntity comment) {
        PostCommentRow row = new PostCommentRow();
        row.setId(comment.getId());
        row.setPostId(comment.getPostId());
        row.setUserId(comment.getUserId());
        row.setText(comment.getText());
        row.setPublishedAt(comment.getPublishedAt());
        row.setUpdatedAt(comment.getUpdatedAt());
        if (this.users != null) {
            row.setUserLogin(this.users.rows().stream().filter(u -> u.getId() == comment.getUserId()).findFirst()
                    .map(u -> u.getLogin()).orElse(null));
        }
        return row;
    }

}
