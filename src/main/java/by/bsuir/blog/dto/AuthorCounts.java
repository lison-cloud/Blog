package by.bsuir.blog.dto;

import java.io.Serializable;

/**
 * What an author page counts of its author, as one viewer may see it: their posts and their comments
 * ({@code PostService.getAuthorCounts}). Read in one query as a projection.
 */
public class AuthorCounts
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long posts;
    private long comments;

    public AuthorCounts() {
    }

    public AuthorCounts(long posts, long comments) {
        this.posts = posts;
        this.comments = comments;
    }

    /** The author's posts the viewer may see */
    public long getPosts() {
        return posts;
    }

    public void setPosts(long posts) {
        this.posts = posts;
    }

    /** The author's comments on posts the viewer may see */
    public long getComments() {
        return comments;
    }

    public void setComments(long comments) {
        this.comments = comments;
    }

    @Override
    public String toString() {
        return "AuthorCounts [posts=" + posts + ", comments=" + comments + "]";
    }
}
