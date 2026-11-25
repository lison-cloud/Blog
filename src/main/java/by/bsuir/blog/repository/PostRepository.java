package by.bsuir.blog.repository;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.exception.PostRepositoryException;

public interface PostRepository
        extends BaseRepository<PostEntity> {

    Optional<PostEntity> getByTitle(String title) throws PostRepositoryException;

    Optional<PostEntity> getBySlug(String slug) throws PostRepositoryException;

    List<PostEntity> getLatestPost() throws PostRepositoryException;

    /** The posts the user commented on, each once, newest first */
    List<PostEntity> getPostWithUserComment(String login) throws PostRepositoryException;

    List<PostEntity> getByTag(String tag) throws PostRepositoryException;

    List<PostEntity> getByUserId(Object userId) throws PostRepositoryException;

    List<PostEntity> getPublishedByUserId(Object userId) throws PostRepositoryException;

    List<PostEntity> getByCategorySlug(String categorySlug) throws PostRepositoryException;

}
