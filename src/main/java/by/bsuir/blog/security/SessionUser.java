package by.bsuir.blog.security;

import java.io.Serializable;
import java.util.Objects;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import by.bsuir.blog.dto.Account;

/**
 * The logged-in user, as the session keeps it under {@link #ATTRIBUTE}: id, login, role and the stamp
 * of the password ({@link Account}), copied from the account when the user logs in or signs up.
 * Nothing else from the account is kept. {@link AccountCheck} compares the copy with the database at
 * the start of every request: a changed role or login replaces it, and a changed password or a
 * deleted account ends the session, so changes made by an admin take effect on the user's next
 * request.
 * <p>
 * Views read it as {@code ${account}} ({@code ${account.login}}, {@code ${account.admin}},
 * {@code ${account.writer}}); a request without it is anonymous.
 */
public final class SessionUser
        implements Serializable {

    /** 2 since the password stamp: a session saved with the old form is dropped, not read without one */
    private static final long serialVersionUID = 2L;

    /** The session attribute that holds the logged-in user */
    public static final String ATTRIBUTE = "account";

    /** The session attribute LocaleFilter keeps the language in */
    public static final String LANGUAGE_ATTRIBUTE = "lang";

    /** The values of {@code user_role.ur_role} that grant something */
    public static final String ADMIN = "admin";
    public static final String WRITER = "writer";

    private final long id;
    private final String login;
    private final String role;
    private final String passwordStamp;

    /** A user with an empty password stamp, which no account has; for tests that need no {@link AccountCheck} */
    public SessionUser(long id, String login, String role) {
        this(id, login, role, "");
    }

    public SessionUser(long id, String login, String role, String passwordStamp) {
        this.id = id;
        this.login = Objects.requireNonNull(login, "login");
        this.role = Objects.requireNonNull(role, "role");
        this.passwordStamp = Objects.requireNonNull(passwordStamp, "passwordStamp");
    }

    /** The session copy of an account */
    public static SessionUser of(Account account) {
        return new SessionUser(account.getId(), account.getLogin(), account.getRole(), account.getPasswordStamp());
    }

    /** The logged-in user of the request's session; empty if there is no session or no one logged in */
    public static Optional<SessionUser> of(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Optional.empty();
        }
        Object user = session.getAttribute(ATTRIBUTE);
        return user instanceof SessionUser ? Optional.of((SessionUser) user) : Optional.empty();
    }

    /**
     * The logged-in user of a request to an action whose {@link AccessRule} requires one; the
     * controller has checked that there is one before the action runs.
     *
     * @throws IllegalStateException
     *             if there is none, which means that the action's rule is wrong
     */
    public static SessionUser current(HttpServletRequest request) {
        return of(request).orElseThrow(
                () -> new IllegalStateException("no logged-in user: the action's access rule must require one"));
    }

    /**
     * Logs the user in: the session gets a new id first, so an id planted before the log-in is worth
     * nothing afterwards, and a new CSRF token, so a token read before is worth nothing either.
     */
    public static void logIn(HttpServletRequest request, Account account) {
        HttpSession session = request.getSession();
        request.changeSessionId();
        CsrfToken.rotate(session);
        session.setAttribute(ATTRIBUTE, SessionUser.of(account));
    }

    /**
     * Logs out: the session is invalidated, so nothing of the account, the CSRF token or a remembered
     * target survives. The chosen language is not about the account, so a new session keeps it.
     */
    public static void logOut(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object language = session.getAttribute(LANGUAGE_ATTRIBUTE);
            session.invalidate();
            if (language != null) {
                request.getSession().setAttribute(LANGUAGE_ATTRIBUTE, language);
            }
        }
    }

    public long getId() {
        return this.id;
    }

    public String getLogin() {
        return this.login;
    }

    public String getRole() {
        return this.role;
    }

    /** The stamp of the password the session was opened with (see {@link Account#getPasswordStamp()}) */
    public String getPasswordStamp() {
        return this.passwordStamp;
    }

    public boolean isAdmin() {
        return ADMIN.equals(this.role);
    }

    /** True for writers and admins: the users who may write posts */
    public boolean isWriter() {
        return WRITER.equals(this.role) || this.isAdmin();
    }

    /** True if this user wrote the post or comment whose author has this login */
    public boolean isAuthor(String authorLogin) {
        return this.login.equals(authorLogin);
    }

    /** True if this user may delete content by this author: their own, or anything for an admin */
    public boolean mayDelete(String authorLogin) {
        return this.isAuthor(authorLogin) || this.isAdmin();
    }

    /**
     * True if this user may edit content whose author has this id: only their own; an admin may delete
     * other people's comments but not put words in their mouths
     */
    public boolean mayEdit(long authorId) {
        return this.id == authorId;
    }

    /** True if this user may delete content whose author has this id: their own, or anything for an admin */
    public boolean mayDelete(long authorId) {
        return this.id == authorId || this.isAdmin();
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof SessionUser)) {
            return false;
        }
        SessionUser that = (SessionUser) other;
        return this.id == that.id && this.login.equals(that.login) && this.role.equals(that.role)
                && this.passwordStamp.equals(that.passwordStamp);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id, this.login, this.role, this.passwordStamp);
    }

    @Override
    public String toString() {
        return "SessionUser [id=" + this.id + ", login=" + this.login + ", role=" + this.role + "]";
    }

}
