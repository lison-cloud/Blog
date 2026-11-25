package by.bsuir.blog.repository;

import java.util.List;

import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;

/** The {@code post_comment} table in memory; like the real queries, it lists comments in id order */
public final class FakePostCommentRepository
        extends FakeBaseRepository<PostCommentEntity>
        implements PostCommentRepository {

    @Override
    protected long idOf(PostCommentEntity row) {
        return row.getId();
    }

    @Override
    protected void setId(PostCommentEntity row, long id) {
        row.setId(id);
    }

    @Override
    public List<PostCommentEntity> getByUserLogin(String login) throws PostCommentRepositoryException {
        return where(c -> c.getUserLogin().equals(login));
    }

    @Override
    public List<PostCommentEntity> getByPostId(Object postId) throws PostCommentRepositoryException {
        long post = ((Number) postId).longValue();
        return where(c -> c.getPostId() == post);
    }

    @Override
    public List<PostCommentEntity> getByPostIdAndUserLogin(Object postId, String login)
            throws PostCommentRepositoryException {
        long post = ((Number) postId).longValue();
        return where(c -> c.getPostId() == post && c.getUserLogin().equals(login));
    }

    @Override
    public void updateUserLogin(String oldLogin, String newLogin) throws PostCommentRepositoryException {
        for (PostCommentEntity comment : where(c -> c.getUserLogin().equals(oldLogin))) {
            comment.setUserLogin(newLogin);
        }
    }

    @Override
    public void removeByPostId(Object postId) throws PostCommentRepositoryException {
        long post = ((Number) postId).longValue();
        rows().stream().filter(c -> c.getPostId() == post).forEach(c -> delete(c.getId()));
    }

}
