package by.bsuir.blog.entities;

import java.io.Serializable;

/**
 * What a request needs to know about the logged-in user's account, read in one join of {@code user}
 * and {@code user_role}: {@code u_id}, {@code u_login}, {@code u_passwordHash} and {@code ur_role}.
 * The hash never leaves the user service.
 */
public class AccountRow
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private String login;
    private String passwordHash;
    private String role;

    public AccountRow() {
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

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    @Override
    public String toString() {
        // the password hash is left out on purpose
        return "AccountRow [id=" + id + ", login=" + login + ", role=" + role + "]";
    }
}
