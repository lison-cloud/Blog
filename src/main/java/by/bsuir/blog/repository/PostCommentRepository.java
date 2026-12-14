package by.bsuir.blog.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.entities.CommentCountRow;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostCommentRow;
import by.bsuir.blog.entities.QueuedCommentRow;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;

/**
 * Comments refer to their author by id ({@code pc_u_id}); the finders read each with its author's
 * login in one join, and list comments oldest first: by {@code pc_publishedAt}, then by id. The
 * finders of a post's or a user's comments return the waiting ones too ({@code pc_approved} false),
 * which the caller shows only to whom {@code security.CommentVisibility} allows; the counts count
 * approved comments only.
 */
public interface PostCommentRepository
        extends BaseRepository<PostCommentEntity> {

    /** Every comment by the user with this id */
    List<PostCommentRow> getByUserId(long userId) throws PostCommentRepositoryException;

    List<PostCommentRow> getByPostId(Object postId) throws PostCommentRepositoryException;

    /** The comment with this id and its author's login; empty if there is none */
    Optional<PostCommentRow> getRow(long commentId) throws PostCommentRepositoryException;

    /**
     * The number of approved comments on each of these posts in one query, as (post id, count) pairs;
     * a post without approved comments has no pair. Empty, without a query, for no ids. A waiting
     * comment is counted nowhere public.
     */
    List<CommentCountRow> countByPostIds(Collection<Long> postIds) throws PostCommentRepositoryException;

    /**
     * Whether the user has an approved comment, in one query by the index on (pc_u_id, pc_approved):
     * what decides that a member's new comment appears at once (decision 11)
     */
    boolean hasApproved(long userId) throws PostCommentRepositoryException;

    /** How many comments wait for approval */
    long countWaiting() throws PostCommentRepositoryException;

    /**
     * One page of the comments that wait for approval, oldest first, each with its author's login and
     * its post's title and slug, in one query
     */
    List<QueuedCommentRow> getWaitingPage(long offset, int limit) throws PostCommentRepositoryException;

    /** Writes the comment's {@code text} and {@code updatedAt} to its row, and nothing else of it */
    void updateText(PostCommentEntity comment) throws PostCommentRepositoryException;

    /** Writes the comment's {@code approved} to its row, and nothing else of it */
    void updateApproved(PostCommentEntity comment) throws PostCommentRepositoryException;

    /** Removes every comment on the post */
    void removeByPostId(Object postId) throws PostCommentRepositoryException;

}
