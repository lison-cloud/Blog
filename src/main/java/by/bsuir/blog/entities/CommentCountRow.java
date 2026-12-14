package by.bsuir.blog.entities;

import java.io.Serializable;

/**
 * The number of comments on one post ({@code pc_p_id} and the computed column {@code total}), as
 * the comment counts of a list page are read
 */
public class CommentCountRow
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long postId;
    private long total;

    public CommentCountRow() {
    }

    public long getPostId() {
        return postId;
    }

    public void setPostId(long postId) {
        this.postId = postId;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }
}
