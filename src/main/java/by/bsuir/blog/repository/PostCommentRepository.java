package by.bsuir.blog.repository;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostCommentRow;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;

/**
 * Comments refer to their author by id ({@code pc_u_id}); the finders read each with its author's
 * login in one join, and list comments oldest first: by {@code pc_publishedAt}, then by id
 */
public interface PostCommentRepository
        extends BaseRepository<PostCommentEntity> {

    /** Every comment by the user with this id */
    List<PostCommentRow> getByUserId(long userId) throws PostCommentRepositoryException;

    List<PostCommentRow> getByPostId(Object postId) throws PostCommentRepositoryException;

    /** The comment with this id and its author's login; empty if there is none */
    Optional<PostCommentRow> getRow(long commentId) throws PostCommentRepositoryException;

    /** Removes every comment on the post */
    void removeByPostId(Object postId) throws PostCommentRepositoryException;

}
