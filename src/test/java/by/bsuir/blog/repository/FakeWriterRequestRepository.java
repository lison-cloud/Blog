package by.bsuir.blog.repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.repository.exception.WriterRequestRepositoryException;

/**
 * An in-memory {@link WriterRequestRepository}: the queries' order and filters; the counts of the
 * admin's list come from the users' posts and comments of the fakes given to {@link #joining}. No
 * locks (tests run on one thread) and no foreign keys.
 */
public final class FakeWriterRequestRepository
        extends FakeBaseRepository<WriterRequestEntity>
        implements WriterRequestRepository {

    private FakeUserRepository users;
    private FakePostRepository posts;
    private FakePostCommentRepository comments;

    /** The tables the admin's list joins; without them the logins are null and the counts 0 */
    public FakeWriterRequestRepository joining(FakeUserRepository users, FakePostRepository posts,
            FakePostCommentRepository comments) {
        this.users = users;
        this.posts = posts;
        this.comments = comments;
        return this;
    }

    @Override
    protected long idOf(WriterRequestEntity row) {
        return row.getId();
    }

    @Override
    protected void setId(WriterRequestEntity row, long id) {
        row.setId(id);
    }

    /** ORDER BY wr_createdAt, wr_id */
    private static final Comparator<WriterRequestEntity> OLDEST_FIRST = Comparator
            .comparing(WriterRequestEntity::getCreatedAt).thenComparing(WriterRequestEntity::getId);

    @Override
    public Optional<WriterRequestEntity> getLatestByUser(long userId) throws WriterRequestRepositoryException {
        return where(r -> r.getUserId() == userId).stream().max(OLDEST_FIRST);
    }

    @Override
    public Optional<WriterRequestEntity> findForUpdate(long id) throws WriterRequestRepositoryException {
        return first(r -> r.getId() == id);
    }

    @Override
    public long countWaiting() throws WriterRequestRepositoryException {
        return where(r -> WriterRequest.WAITING.equals(r.getStatus())).size();
    }

    @Override
    public List<WriterRequest> getWaitingPage(long offset, int limit) throws WriterRequestRepositoryException {
        return where(r -> WriterRequest.WAITING.equals(r.getStatus())).stream().sorted(OLDEST_FIRST).skip(offset)
                .limit(limit).map(this::summary).collect(Collectors.toList());
    }

    private WriterRequest summary(WriterRequestEntity entity) {
        WriterRequest request = new WriterRequest();
        request.setId(entity.getId());
        request.setUserId(entity.getUserId());
        request.setNote(entity.getNote());
        request.setStatus(entity.getStatus());
        request.setReason(entity.getReason());
        request.setCreatedAt(entity.getCreatedAt());
        request.setDecidedAt(entity.getDecidedAt());
        if (this.users != null) {
            this.users.rows().stream().filter(u -> u.getId() == entity.getUserId()).findFirst()
                    .ifPresent(u -> request.setUserLogin(u.getLogin()));
            request.setPosts(this.posts.rows().stream().filter(p -> p.getUserId() == entity.getUserId()).count());
            request.setComments(this.comments.rows().stream().filter(c -> c.getUserId() == entity.getUserId()).count());
        }
        return request;
    }
}
