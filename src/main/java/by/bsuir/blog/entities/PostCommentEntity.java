package by.bsuir.blog.entities;

import java.io.Serializable;
import java.sql.Timestamp;

public class PostCommentEntity
        implements Serializable {

    private long id;
    private String text;
    private Timestamp publishedAt;
    /** When its author last edited it; null if never */
    private Timestamp updatedAt;

    /** The author's {@code user.u_id}; the author's login is read with a join ({@link PostCommentRow}) */
    private long userId;

    private long postId;
    /**
     * Whether others see it: false while it waits for an admin's approval ({@code pc_approved},
     * decision 11)
     */
    private boolean approved;

    public PostCommentEntity() {
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Timestamp getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Timestamp publishedAt) {
        this.publishedAt = publishedAt;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public long getPostId() {
        return postId;
    }

    public void setPostId(long postId) {
        this.postId = postId;
    }

    public boolean isApproved() {
        return approved;
    }

    public void setApproved(boolean approved) {
        this.approved = approved;
    }

}
