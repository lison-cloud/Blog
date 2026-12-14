package by.bsuir.blog.repository.impl;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.entities.LikeCountRow;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.repository.ReactionRepository;
import by.bsuir.blog.repository.exception.ReactionRepositoryException;

/** Likes and bookmarks in raw SQL: the tables have composite keys and no id, so no criteria query or Table of theirs */
public class ReactionRepositoryImpl
        implements ReactionRepository {

    private final EntityManager entityManager;
    private final Table likeCountTable;
    private final Table reactionsTable;

    public ReactionRepositoryImpl(EntityManager entityManager, Metadata metadata) {
        this.entityManager = entityManager;
        this.likeCountTable = metadata.entityTable(LikeCountRow.class);
        this.reactionsTable = metadata.entityTable(Reactions.class);
    }

    @Override
    public void addLike(long postId, long userId, Timestamp at) throws ReactionRepositoryException {
        try {
            // a second like of the same member changes nothing, not even the date of the first; a
            // missing post or member is still refused by the foreign keys
            this.entityManager.createQuery("INSERT INTO post_like(pl_p_id, pl_u_id, pl_createdAt) VALUES (?, ?, ?)"
                    + " ON DUPLICATE KEY UPDATE pl_p_id = pl_p_id;", Arrays.<Object>asList(postId, userId, at));
        } catch (MapperException e) {
            throw new ReactionRepositoryException(e);
        }
    }

    @Override
    public void removeLike(long postId, long userId) throws ReactionRepositoryException {
        try {
            this.entityManager.createQuery("DELETE FROM post_like WHERE pl_p_id = ? AND pl_u_id = ?;",
                    Arrays.<Object>asList(postId, userId));
        } catch (MapperException e) {
            throw new ReactionRepositoryException(e);
        }
    }

    @Override
    public void addBookmark(long postId, long userId, Timestamp at) throws ReactionRepositoryException {
        try {
            this.entityManager.createQuery("INSERT INTO bookmark(b_u_id, b_p_id, b_createdAt) VALUES (?, ?, ?)"
                    + " ON DUPLICATE KEY UPDATE b_p_id = b_p_id;", Arrays.<Object>asList(userId, postId, at));
        } catch (MapperException e) {
            throw new ReactionRepositoryException(e);
        }
    }

    @Override
    public void removeBookmark(long postId, long userId) throws ReactionRepositoryException {
        try {
            this.entityManager.createQuery("DELETE FROM bookmark WHERE b_u_id = ? AND b_p_id = ?;",
                    Arrays.<Object>asList(userId, postId));
        } catch (MapperException e) {
            throw new ReactionRepositoryException(e);
        }
    }

    @Override
    public List<LikeCountRow> countLikesByPostIds(Collection<Long> postIds) throws ReactionRepositoryException {
        if (postIds.isEmpty()) {
            return new ArrayList<>();
        }
        String marks = String.join(",", Collections.nCopies(postIds.size(), "?"));
        try {
            // pl_p_id starts the primary key, so this reads only these posts' likes
            return this.entityManager.<LikeCountRow>createQuery("SELECT pl_p_id, COUNT(*) AS total FROM post_like"
                    + " WHERE pl_p_id IN (" + marks + ") GROUP BY pl_p_id;", new ArrayList<Object>(postIds),
                    this.likeCountTable).getResultList();
        } catch (MapperException e) {
            throw new ReactionRepositoryException(e);
        }
    }

    @Override
    public Reactions getReactions(long postId, long userId) throws ReactionRepositoryException {
        try {
            // lookups in the primary keys, in one statement
            Reactions reactions = this.entityManager.<Reactions>createQuery(
                    "SELECT (SELECT COUNT(*) FROM post_like WHERE pl_p_id = ?) AS likes,"
                            + " (SELECT COUNT(*) FROM post_like WHERE pl_p_id = ? AND pl_u_id = ?) AS liked,"
                            + " (SELECT COUNT(*) FROM bookmark WHERE b_u_id = ? AND b_p_id = ?) AS saved;",
                    Arrays.<Object>asList(postId, postId, userId, userId, postId), this.reactionsTable)
                    .getSingleResult();
            return reactions == null ? new Reactions() : reactions;
        } catch (MapperException e) {
            throw new ReactionRepositoryException(e);
        }
    }

    @Override
    public void removeByPostId(long postId) throws ReactionRepositoryException {
        try {
            this.entityManager.createQuery("DELETE FROM post_like WHERE pl_p_id = ?;", postId);
            this.entityManager.createQuery("DELETE FROM bookmark WHERE b_p_id = ?;", postId);
        } catch (MapperException e) {
            throw new ReactionRepositoryException(e);
        }
    }
}
