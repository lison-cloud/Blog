package by.bsuir.blog.dto;

import java.io.Serializable;
import java.sql.Timestamp;

public class PostComment
        implements Serializable {

    private long id;
    private String text;
    private Timestamp publishedAt;
    /** When its author last edited it; null if never */
    private Timestamp updatedAt;
    /** The author's id, which ownership checks compare; the login is only for showing */
    private long userId;
    /** The post it is on */
    private long postId;
    private String userLogin;
    /**
     * Whether everyone sees it; a waiting comment (false) is shown only to its author and to admins
     * ({@code security.CommentVisibility})
     */
    private boolean approved;
    /** The title and slug of its post: set only for the admin's queue, null elsewhere */
    private String postTitle;
    private String postSlug;

    public PostComment() {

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

    public long getPostId() {
        return postId;
    }

    public void setPostId(long postId) {
        this.postId = postId;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public String getUserLogin() {
        return userLogin;
    }

    public void setUserLogin(String login) {
        this.userLogin = login;
    }

    public boolean isApproved() {
        return approved;
    }

    public void setApproved(boolean approved) {
        this.approved = approved;
    }

    public String getPostTitle() {
        return postTitle;
    }

    public void setPostTitle(String postTitle) {
        this.postTitle = postTitle;
    }

    public String getPostSlug() {
        return postSlug;
    }

    public void setPostSlug(String postSlug) {
        this.postSlug = postSlug;
    }

    @Override
    public String toString() {
        return "PostComment [id=" + id + ", stamp=" + publishedAt + ", text=" + text + ", userId=" + userId + ", userLogin=" + userLogin
                + ", approved=" + approved + "]";
    }

}
