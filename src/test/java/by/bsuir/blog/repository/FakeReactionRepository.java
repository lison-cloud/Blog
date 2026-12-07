package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.entities.LikeCountRow;
import by.bsuir.blog.repository.exception.ReactionRepositoryException;

/**
 * The likes and bookmarks in memory, keyed by post and member as the primary keys of post_like and
 * bookmark are; like the other fakes, it checks no foreign keys (a like of a post that does not
 * exist is stored). Built with the post fake, it gives it the bookmarks for PostFilter.savedBy.
 */
public final class FakeReactionRepository
        implements ReactionRepository {

    /** A like or a bookmark: its post, its member and when it was made */
    public static final class Mark {
        public final long postId;
        public final long userId;
        public final Timestamp at;

        Mark(long postId, long userId, Timestamp at) {
            this.postId = postId;
            this.userId = userId;
            this.at = at;
        }

        boolean is(long postId, long userId) {
            return this.postId == postId && this.userId == userId;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Mark && ((Mark) other).is(this.postId, this.userId)
                    && Objects.equals(((Mark) other).at, this.at);
        }

        @Override
        public int hashCode() {
            return Objects.hash(this.postId, this.userId);
        }
    }

    private final List<Mark> likes = new ArrayList<>();
    private final List<Mark> bookmarks = new ArrayList<>();

    /** Likes and bookmarks without the saved list */
    public FakeReactionRepository() {
    }

    /** Likes and bookmarks whose saved list the post fake reads */
    public FakeReactionRepository(FakePostRepository posts) {
        posts.reactionsAre(this);
    }

    /** The stored bookmarks, in the order they were made */
    public List<Mark> bookmarks() {
        return new ArrayList<>(this.bookmarks);
    }

    @Override
    public void addBookmark(long postId, long userId, Timestamp at) throws ReactionRepositoryException {
        if (this.bookmarks.stream().noneMatch(b -> b.is(postId, userId))) {
            this.bookmarks.add(new Mark(postId, userId, at));
        }
    }

    @Override
    public void removeBookmark(long postId, long userId) throws ReactionRepositoryException {
        this.bookmarks.removeIf(b -> b.is(postId, userId));
    }

    /** Counts the calls of {@link #countLikesByPostIds}, for tests of how many queries a page costs */
    public int countQueries;

    /** The stored likes, in the order they were made */
    public List<Mark> likes() {
        return new ArrayList<>(this.likes);
    }

    @Override
    public void addLike(long postId, long userId, Timestamp at) throws ReactionRepositoryException {
        // ON DUPLICATE KEY UPDATE pl_p_id = pl_p_id: the first like stays as it was
        if (this.likes.stream().noneMatch(l -> l.is(postId, userId))) {
            this.likes.add(new Mark(postId, userId, at));
        }
    }

    @Override
    public void removeLike(long postId, long userId) throws ReactionRepositoryException {
        this.likes.removeIf(l -> l.is(postId, userId));
    }

    @Override
    public List<LikeCountRow> countLikesByPostIds(Collection<Long> postIds) throws ReactionRepositoryException {
        if (postIds.isEmpty()) {
            return new ArrayList<>();
        }
        this.countQueries++;
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (Mark like : this.likes) {
            if (postIds.contains(like.postId)) {
                counts.merge(like.postId, 1L, Long::sum);
            }
        }
        List<LikeCountRow> rows = new ArrayList<>();
        counts.forEach((postId, total) -> {
            LikeCountRow row = new LikeCountRow();
            row.setPostId(postId);
            row.setTotal(total);
            rows.add(row);
        });
        return rows;
    }

    @Override
    public Reactions getReactions(long postId, long userId) throws ReactionRepositoryException {
        long likes = this.likes.stream().filter(l -> l.postId == postId).count();
        return new Reactions(likes, this.likes.stream().anyMatch(l -> l.is(postId, userId)),
                this.bookmarks.stream().anyMatch(b -> b.is(postId, userId)));
    }

    @Override
    public void removeByPostId(long postId) throws ReactionRepositoryException {
        this.likes.removeIf(l -> l.postId == postId);
        this.bookmarks.removeIf(b -> b.postId == postId);
    }
}
