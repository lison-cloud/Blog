package by.bsuir.blog.dto;

import java.io.Serializable;

/**
 * The account of a logged-in user as the session keeps it: id, login, role, and a stamp of the
 * password. The stamp is a digest of the stored password hash, not the hash itself: it changes when
 * the password changes (by the user or by an admin's reset), so a session that was opened with the
 * old password can be recognised and ended. Immutable.
 */
public final class Account
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private final long id;
    private final String login;
    private final String role;
    private final String passwordStamp;

    public Account(long id, String login, String role, String passwordStamp) {
        this.id = id;
        this.login = login;
        this.role = role;
        this.passwordStamp = passwordStamp;
    }

    public long getId() {
        return id;
    }

    public String getLogin() {
        return login;
    }

    public String getRole() {
        return role;
    }

    public String getPasswordStamp() {
        return passwordStamp;
    }

    @Override
    public String toString() {
        return "Account [id=" + id + ", login=" + login + ", role=" + role + "]";
    }
}
