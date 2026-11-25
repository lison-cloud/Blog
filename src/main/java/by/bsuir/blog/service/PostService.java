package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public interface PostService {

    List<Post> getAll() throws PostServiceException;

    /**
     * Page {@code page} (from 1) of the published posts, newest first, each with its author, category
     * and tags; empty if there is no such page (page 1 always exists, possibly with no posts)
     */
    Optional<Page<Post>> getLatestPost(int page) throws PostServiceException;

    /** Page {@code page} of the published posts with this tag (by title); empty if there is no such page */
    Optional<Page<Post>> getTagPost(String tag, int page) throws ValidationException, PostServiceException;

    /** Page {@code page} of the published posts in this category (by slug); empty if there is no such page */
    Optional<Page<Post>> getCategoryPost(String categorySlug, int page)
            throws ValidationException, PostServiceException;

    /**
     * The posts the user commented on, each once and newest first, with the title, slug, author,
     * published flag and that user's comments on it; drafts included, which the
     * caller filters with {@code PostVisibility}
     */
    List<Post> getWithUserComment(String login) throws ValidationException, PostServiceException;

    /**
     * Page {@code page} of every post of the user, drafts included, newest first (a draft by its
     * creation date); for the user's own list. Empty if there is no such page; an unknown login has
     * one empty page.
     */
    Optional<Page<Post>> getUserPost(String login, int page) throws ValidationException, PostServiceException;

    /** Page {@code page} of the user's published posts; as {@link #getUserPost} otherwise */
    Optional<Page<Post>> getPublishedUserPost(String login, int page)
            throws ValidationException, PostServiceException;

    Optional<Post> getBySlug(String slug) throws ValidationException, PostServiceException;

    /** The post with this id, with its author, category, tags and comments; empty if there is none */
    Optional<Post> getById(long postId) throws ValidationException, PostServiceException;

    /** Stores a new post; its slug is made from the title, and {@code post} gets the id and the slug */
    void save(Post post) throws ValidationException, PostServiceException;

    void update(Post post) throws ValidationException, PostServiceException;

    void delete(long postId) throws ValidationException, PostServiceException;
}
