package by.bsuir.blog.dto;

import java.io.Serializable;

/**
 * What the post page shows of the members' reactions to a post (S14): how many members like it, and
 * whether the viewer likes it and has saved it, read in one query. {@code liked} and {@code saved}
 * are counts, 0 or 1 (the primary keys allow one per member and post), so that they are read like
 * the other count.
 */
public class Reactions
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long likes;
    private long liked;
    private long saved;

    public Reactions() {
    }

    public Reactions(long likes, boolean liked, boolean saved) {
        this.likes = likes;
        this.liked = liked ? 1 : 0;
        this.saved = saved ? 1 : 0;
    }

    /** How many members like the post */
    public long getLikes() {
        return likes;
    }

    public void setLikes(long likes) {
        this.likes = likes;
    }

    /** Whether the viewer likes the post; false for an anonymous reader */
    public boolean isLiked() {
        return liked > 0;
    }

    /** Whether the viewer saved the post for later; false for an anonymous reader */
    public boolean isSaved() {
        return saved > 0;
    }

    public long getSavedCount() {
        return saved;
    }

    public void setSavedCount(long saved) {
        this.saved = saved;
    }

    public long getLikedCount() {
        return liked;
    }

    public void setLikedCount(long liked) {
        this.liked = liked;
    }
}
