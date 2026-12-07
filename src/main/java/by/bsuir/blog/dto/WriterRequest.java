package by.bsuir.blog.dto;

import java.io.Serializable;
import java.sql.Timestamp;

/**
 * A request to become a writer as the pages show it (S15): the member's own state on their request
 * page, and the admin's list, where it also carries the member's login and the numbers of their posts
 * and comments (read with it in one query)
 */
public class WriterRequest
        implements Serializable {

    private static final long serialVersionUID = 1L;

    /** The values of {@code wr_status} */
    public static final String WAITING = "waiting";
    public static final String APPROVED = "approved";
    public static final String DECLINED = "declined";

    private long id;
    private long userId;
    private String userLogin;
    private String note;
    private String status;
    private String reason;
    private Timestamp createdAt;
    private Timestamp decidedAt;
    /** The member's posts and comments, all of them (for the admin's list); 0 elsewhere */
    private long posts;
    private long comments;

    public WriterRequest() {
    }

    public boolean isWaiting() {
        return WAITING.equals(this.status);
    }

    public boolean isApproved() {
        return APPROVED.equals(this.status);
    }

    public boolean isDeclined() {
        return DECLINED.equals(this.status);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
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

    public void setUserLogin(String userLogin) {
        this.userLogin = userLogin;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Timestamp decidedAt) {
        this.decidedAt = decidedAt;
    }

    public long getPosts() {
        return posts;
    }

    public void setPosts(long posts) {
        this.posts = posts;
    }

    public long getComments() {
        return comments;
    }

    public void setComments(long comments) {
        this.comments = comments;
    }

    @Override
    public String toString() {
        return "WriterRequest [id=" + id + ", userId=" + userId + ", status=" + status + "]";
    }
}
