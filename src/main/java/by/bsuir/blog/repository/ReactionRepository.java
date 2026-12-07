package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;

import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.entities.LikeCountRow;
import by.bsuir.blog.repository.exception.ReactionRepositoryException;

/**
 * The members' reactions to posts (S14): their likes ({@code post_like}), keyed by post and member.
 * The rows have no id of their own, so this is no {@link BaseRepository}. Every method is one
 * statement.
 */
public interface ReactionRepository {

    /**
     * The member's like of the post, made at {@code at}; nothing changes if the member likes it
     * already (one like per member and post, the primary key)
     */
    void addLike(long postId, long userId, Timestamp at) throws ReactionRepositoryException;

    /** Takes the member's like of the post back; nothing if there is none */
    void removeLike(long postId, long userId) throws ReactionRepositoryException;

    /**
     * How many likes each of these posts has, one row per post with likes (none for a post without),
     * in one {@code IN} query; nothing is asked for no posts
     */
    List<LikeCountRow> countLikesByPostIds(Collection<Long> postIds) throws ReactionRepositoryException;

    /**
     * How many likes the post has and whether the member with this id likes it (0 for an anonymous
     * reader, who likes nothing), in one query
     */
    Reactions getReactions(long postId, long userId) throws ReactionRepositoryException;

    /** Deletes every like of the post, before the post itself is deleted */
    void removeByPostId(long postId) throws ReactionRepositoryException;
}
