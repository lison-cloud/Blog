package by.bsuir.blog.dto;

import java.io.Serializable;
import java.sql.Timestamp;

/**
 * A user as the admin's list of users shows them: id, login, email, role, registration date (none if
 * they have no user_info row) and how many posts and comments they wrote; read in one query for a
 * whole page ({@code u_id}, {@code u_login}, {@code u_email}, {@code ur_role}, {@code ui_registeredAt},
 * and the computed {@code posts} and {@code comments})
 */
public class UserSummary
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private String login;
    private String email;
    private String role;
    private Timestamp registeredAt;
    private long posts;
    private long comments;

    public UserSummary() {
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getLogin() {
        return login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Timestamp getRegisteredAt() {
        return registeredAt;
    }

    public void setRegisteredAt(Timestamp registeredAt) {
        this.registeredAt = registeredAt;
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

    /** Whether the user has written nothing, so that they can be deleted */
    public boolean isWithoutContent() {
        return this.posts == 0 && this.comments == 0;
    }

    @Override
    public String toString() {
        return "UserSummary [id=" + id + ", login=" + login + ", role=" + role + ", posts=" + posts
                + ", comments=" + comments + "]";
    }
}
