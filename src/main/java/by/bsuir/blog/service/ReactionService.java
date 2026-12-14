package by.bsuir.blog.service;

import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.service.exception.ReactionServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * The members' reactions to posts (S14): likes and bookmarks (the list of saved posts is
 * {@code PostService.getSavedPost}). Whether the member may see the post, and whether
 * the public may (only such a post can be liked), is checked by the actions on the stored post, as
 * every visibility is ({@code PostVisibility}); the numbers on the cards come with the lists
 * ({@code PostService}).
 */
public interface ReactionService {

    /**
     * The post's number of likes and whether the viewer likes it and has saved it, in one query
     *
     * @param viewerId
     *            the id of the logged-in member, 0 for an anonymous reader
     */
    Reactions getReactions(long postId, long viewerId) throws ValidationException, ReactionServiceException;

    /** The member likes the post, dated now; liking it again changes nothing */
    void like(long postId, long userId) throws ValidationException, ReactionServiceException;

    /** The member takes their like of the post back; nothing if there is none */
    void unlike(long postId, long userId) throws ValidationException, ReactionServiceException;

    /** The member saves the post for later, dated now; saving it again changes nothing */
    void save(long postId, long userId) throws ValidationException, ReactionServiceException;

    /** The member unsaves the post; nothing if it is not saved */
    void unsave(long postId, long userId) throws ValidationException, ReactionServiceException;
}
