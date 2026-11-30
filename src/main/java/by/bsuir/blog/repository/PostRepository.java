package by.bsuir.blog.repository;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.repository.exception.PostRepositoryException;

public interface PostRepository
        extends BaseRepository<PostEntity> {

    Optional<PostEntity> getByTitle(String title) throws PostRepositoryException;

    Optional<PostEntity> getBySlug(String slug) throws PostRepositoryException;

    /**
     * The posts the user with this id commented on, each once, newest first, with their authors' logins and their
     * categories in one query; the content is cut as {@link #getPage} cuts it
     */
    List<PostRow> getPostWithUserComment(long userId) throws PostRepositoryException;

    /** Every post of the user, drafts included, newest first */
    List<PostEntity> getByUserId(Object userId) throws PostRepositoryException;

    /**
     * One page of the posts that pass the filter, each with its author's login and its category, in
     * one query: newest first by publication date (a draft by its creation date), then by id, so that
     * consecutive pages neither repeat nor skip a post. The content is cut to the first
     * {@link #LIST_CONTENT_LENGTH} characters, enough for an excerpt.
     *
     * @param offset
     *            how many posts to skip, 0 or more
     * @param limit
     *            how many to return at most, 1 or more
     */
    List<PostRow> getPage(PostFilter filter, long offset, int limit) throws PostRepositoryException;

    /** How many posts pass the filter */
    long count(PostFilter filter) throws PostRepositoryException;

    /** How much of a post's body {@link #getPage} reads */
    int LIST_CONTENT_LENGTH = 2000;

}
