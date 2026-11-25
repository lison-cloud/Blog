package by.bsuir.blog.repository;

import java.util.List;

import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;

/** The finders list comments oldest first: by {@code pc_publishedAt}, then by id */
public interface PostCommentRepository
        extends BaseRepository<PostCommentEntity> {

    List<PostCommentEntity> getByUserLogin(String login) throws PostCommentRepositoryException;

    List<PostCommentEntity> getByPostId(Object postId) throws PostCommentRepositoryException;

    List<PostCommentEntity> getByPostIdAndUserLogin(Object postId, String login) throws PostCommentRepositoryException;

    /** Removes every comment on the post */
    void removeByPostId(Object postId) throws PostCommentRepositoryException;

    /** Changes the author login of every comment by {@code oldLogin}, which names its author by login */
    void updateUserLogin(String oldLogin, String newLogin) throws PostCommentRepositoryException;

}
