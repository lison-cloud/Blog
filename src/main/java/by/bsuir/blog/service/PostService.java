package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public interface PostService {

    List<Post> getAll() throws PostServiceException;

    List<Post> getLatestPost() throws PostServiceException;

    List<Post> getTagPost(String tag) throws ValidationException, PostServiceException;

    List<Post> getCategoryPost(String categoryTitle) throws ValidationException, PostServiceException;

    /**
     * The posts the user commented on, each once and newest first, with the title, slug, author,
     * published flag and that user's comments on it; drafts included, which the
     * caller filters with {@code PostVisibility}
     */
    List<Post> getWithUserComment(String login) throws ValidationException, PostServiceException;

    List<Post> getUserPost(String login) throws ValidationException, PostServiceException;

    List<Post> getPublishedUserPost(String login) throws ValidationException, PostServiceException;

    Optional<Post> getBySlug(String slug) throws ValidationException, PostServiceException;

    /** The post with this id, with its author, category, tags and comments; empty if there is none */
    Optional<Post> getById(long postId) throws ValidationException, PostServiceException;

    /** Stores a new post; its slug is made from the title, and {@code post} gets the id and the slug */
    void save(Post post) throws ValidationException, PostServiceException;

    void update(Post post) throws ValidationException, PostServiceException;

    void delete(long postId) throws ValidationException, PostServiceException;
}
