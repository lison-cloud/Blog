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
import by.bsuir.blog.entities.QueuedCommentRow;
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

    /** As the GROUP BY counts: a pair for each post with approved comments, none for a post without */
    @Override
    public List<CommentCountRow> countByPostIds(Collection<Long> postIds) throws PostCommentRepositoryException {
        if (postIds.isEmpty()) {
            return new ArrayList<>();
        }
        this.countQueries++;
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (PostCommentEntity comment : rows()) {
            if (postIds.contains(comment.getPostId()) && comment.isApproved()) {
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

    /** Counts the calls of {@link #hasApproved} */
    public int approvedQueries;

    @Override
    public boolean hasApproved(long userId) throws PostCommentRepositoryException {
        this.approvedQueries++;
        return rows().stream().anyMatch(c -> c.getUserId() == userId && c.isApproved());
    }

    @Override
    public long countWaiting() throws PostCommentRepositoryException {
        return rows().stream().filter(c -> !c.isApproved()).count();
    }

    /** The posts' titles and slugs for the queue's rows; none if the test gives no posts */
    private FakePostRepository posts;

    void postsAre(FakePostRepository posts) {
        this.posts = posts;
    }

    @Override
    public List<QueuedCommentRow> getWaitingPage(long offset, int limit) throws PostCommentRepositoryException {
        return where(c -> !c.isApproved()).stream().skip(offset).limit(limit).map(c -> {
            PostCommentRow row = row(c);
            QueuedCommentRow queued = new QueuedCommentRow();
            queued.setId(row.getId());
            queued.setPostId(row.getPostId());
            queued.setUserId(row.getUserId());
            queued.setText(row.getText());
            queued.setPublishedAt(row.getPublishedAt());
            queued.setUpdatedAt(row.getUpdatedAt());
            queued.setApproved(row.isApproved());
            queued.setUserLogin(row.getUserLogin());
            if (this.posts != null) {
                this.posts.rows().stream().filter(p -> p.getId() == c.getPostId()).findFirst().ifPresent(p -> {
                    queued.setPostTitle(p.getTitle());
                    queued.setPostSlug(p.getSlug());
                });
            }
            return queued;
        }).collect(Collectors.toList());
    }

    /** As the UPDATE of the two columns: the stored row gets the text and its date, nothing else */
    @Override
    public void updateText(PostCommentEntity comment) throws PostCommentRepositoryException {
        rows().stream().filter(c -> c.getId() == comment.getId()).findFirst().ifPresent(stored -> {
            stored.setText(comment.getText());
            stored.setUpdatedAt(comment.getUpdatedAt());
        });
    }

    /** As the UPDATE of pc_approved: the stored row gets the flag, nothing else */
    @Override
    public void updateApproved(PostCommentEntity comment) throws PostCommentRepositoryException {
        rows().stream().filter(c -> c.getId() == comment.getId()).findFirst()
                .ifPresent(stored -> stored.setApproved(comment.isApproved()));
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
        row.setApproved(comment.isApproved());
        if (this.users != null) {
            row.setUserLogin(this.users.rows().stream().filter(u -> u.getId() == comment.getUserId()).findFirst()
                    .map(u -> u.getLogin()).orElse(null));
        }
        return row;
    }

}
