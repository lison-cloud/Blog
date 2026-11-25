package by.bsuir.blog.security;

import java.io.Serializable;
import java.util.Objects;
import java.util.Optional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import by.bsuir.blog.dto.User;

/**
 * The logged-in user, as the session keeps it under {@link #ATTRIBUTE}: id, login and role, copied
 * from the account when the user logs in or signs up. Nothing else from the account is kept, and the
 * copy is not refreshed: a role or login changed in the database takes effect at the next log-in.
 * <p>
 * Views read it as {@code ${account}} ({@code ${account.login}}, {@code ${account.admin}},
 * {@code ${account.writer}}); a request without it is anonymous.
 */
public final class SessionUser
        implements Serializable {

    private static final long serialVersionUID = 1L;

    /** The session attribute that holds the logged-in user */
    public static final String ATTRIBUTE = "account";

    /** The values of {@code user_role.ur_role} that grant something */
    public static final String ADMIN = "admin";
    public static final String WRITER = "writer";

    private final long id;
    private final String login;
    private final String role;

    public SessionUser(long id, String login, String role) {
        this.id = id;
        this.login = Objects.requireNonNull(login, "login");
        this.role = Objects.requireNonNull(role, "role");
    }

    /** The session copy of an account that has just logged in or signed up */
    public static SessionUser of(User user) {
        return new SessionUser(user.getId(), user.getLogin(), user.getUserRole());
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
    public static void logIn(HttpServletRequest request, User user) {
        HttpSession session = request.getSession();
        request.changeSessionId();
        CsrfToken.rotate(session);
        session.setAttribute(ATTRIBUTE, SessionUser.of(user));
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

    @Override
    public String toString() {
        return "SessionUser [id=" + this.id + ", login=" + this.login + ", role=" + this.role + "]";
    }

}
