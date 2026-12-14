package by.bsuir.blog.session;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.dto.SessionRecord;
import by.bsuir.blog.service.SessionService;
import by.bsuir.blog.service.exception.SessionServiceException;

/**
 * The session of one request, kept in the store ({@link SessionService}) instead of Tomcat's memory,
 * so that every Tomcat instance sees the same sessions. {@code SessionFilter} makes one per request
 * and keeps it in a request attribute, so that the error page of the request (a dispatch of its own,
 * which the filter wraps again) sees the same session.
 * <ul>
 * <li><b>Reading is lazy.</b> Nothing is read until the request asks for its session; a request
 * without the cookie {@link #COOKIE} has none, which costs no statement, and a request with it costs
 * one SELECT, the first time. An unknown, expired or malformed cookie is no session: it never becomes
 * one (an attacker cannot choose a victim's session id), a new session always gets a new random
 * token, and the stale cookie is cleared.</li>
 * <li><b>Writing happens before the browser can see the response</b>: {@link #flush} is called by
 * {@link SessionResponse} before a redirect, an error, a flush and the first byte of the body that
 * follows a change, and by the filter at the end of the request. A new session is inserted (and some
 * expired ones deleted), changed attributes are written in one UPDATE that also moves the expiry,
 * and a session that changed nothing has its expiry moved at most once a minute. An invalidated
 * session is deleted, and its cookie cleared unless a new session replaces it.</li>
 * <li><b>Concurrent requests of one session</b> (two tabs) each write only after checking the
 * version they read; a request that finds a newer version reads it, replays its own changes on it
 * and writes again, so neither loses the other's change. A request whose session was deleted
 * meanwhile (logged out in another tab) does not bring it back, except a log-in, which stores the
 * session anew.</li>
 * <li><b>Log-in</b> ({@link #changeId}) gives the session a new token; the row moves to it in the
 * same statement that writes the new attributes, and the browser gets the new cookie.</li>
 * <li><b>A failure of the store</b> is an exception for the request (a page then fails as it does when
 * the database is down) and leaves the rest of the request, its error page included, without a
 * session.</li>
 * </ul>
 */
public final class SessionState {

    private static final Logger LOGGER = LogManager.getLogger(SessionState.class);

    /** The request attribute that holds the request's state */
    public static final String ATTRIBUTE = SessionState.class.getName();

    /** The cookie that carries the session's token */
    public static final String COOKIE = "BLOG_SESSION";

    /** How many times a write is replayed on a newer version before the request gives up */
    private static final int ATTEMPTS = 3;

    private final SessionService service;
    private final ServletContext context;
    /** The cookie's value as the browser sent it; null without the cookie */
    private final String requestedToken;
    private final String cookiePath;
    private final boolean secure;

    /** Whether the requested session has been looked up */
    private boolean looked;
    /** Whether the requested session was found */
    private boolean found;
    /** Whether the store failed in this request: no session for the rest of it */
    private boolean broken;

    /** The session, or null if the request has none (yet, or any more) */
    private StoredSession session;
    /** The token the session's row is stored under, null while it is not stored; it differs after a log-in */
    private String storedToken;
    /** The version of the stored row this request read or wrote last */
    private long version;
    /** The session as last read or written, for {@link SessionService#touchIfDue}; null after a write */
    private SessionRecord record;
    /** The attributes changed since the last write: name to new value, or to null if removed */
    private final Map<String, Object> changes = new LinkedHashMap<>();
    /** Tokens of invalidated sessions whose rows are still to be deleted */
    private final List<String> deletions = new ArrayList<>();
    /** The token the browser holds now: the one it sent, then the last one given in a cookie; null for none */
    private String browserToken;

    SessionState(SessionService service, ServletContext context, String requestedToken, String contextPath,
            boolean secure) {
        this.service = service;
        this.context = context;
        this.requestedToken = requestedToken;
        this.browserToken = requestedToken;
        this.cookiePath = contextPath.isEmpty() ? "/" : contextPath;
        this.secure = secure;
    }

    /** The state of the request, made by the first call and kept in a request attribute */
    public static SessionState of(HttpServletRequest request, SessionService service) {
        Object existing = request.getAttribute(ATTRIBUTE);
        if (existing instanceof SessionState) {
            return (SessionState) existing;
        }
        SessionState state = new SessionState(service, request.getServletContext(), requestedToken(request),
                request.getContextPath(), request.isSecure());
        request.setAttribute(ATTRIBUTE, state);
        return state;
    }

    /** The value of the session cookie, the first one if the browser sent several; null if none */
    private static String requestedToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    String id(String token) {
        return this.service.id(token);
    }

    Duration idleTimeout() {
        return this.service.idleTimeout();
    }

    /**
     * The request's session, as {@code HttpServletRequest.getSession(create)}: the stored one the
     * cookie names, else a new one if {@code create}, else null
     *
     * @throws SessionStoreException
     *             if the store cannot be read, or a session is to be created when the store has failed
     * @throws IllegalStateException
     *             if a session is to be created after the response was committed: its cookie could no
     *             longer be sent
     */
    HttpSession getSession(boolean create, HttpServletResponse response) {
        lookUp();
        if (this.session != null || !create) {
            return this.session;
        }
        if (this.broken) {
            throw new SessionStoreException("the session store failed earlier in this request", null);
        }
        if (response.isCommitted()) {
            throw new IllegalStateException("Cannot create a session after the response has been committed");
        }
        long now = System.currentTimeMillis();
        this.session = new StoredSession(this, this.context, this.service.newToken(), Collections.emptyMap(), now,
                now, true);
        this.storedToken = null;
        this.record = null;
        this.changes.clear();
        return this.session;
    }

    /** Reads the requested session once; a request without the cookie reads nothing */
    private void lookUp() {
        if (this.looked) {
            return;
        }
        this.looked = true;
        if (this.requestedToken == null) {
            return;
        }
        Optional<SessionRecord> stored;
        try {
            stored = this.service.find(this.requestedToken);
        } catch (SessionServiceException e) {
            this.broken = true;
            throw new SessionStoreException("Cannot read the session", e);
        }
        if (!stored.isPresent()) {
            return;
        }
        Map<String, Object> attributes;
        try {
            attributes = SessionAttributes.decode(stored.get().getData());
        } catch (IllegalArgumentException e) {
            // a row this version cannot read is no session; it expires by itself
            LOGGER.error("Ignored a stored session whose attributes cannot be read: {}", e.getMessage());
            return;
        }
        this.found = true;
        this.session = new StoredSession(this, this.context, this.requestedToken, attributes,
                stored.get().getCreatedAt().toEpochMilli(), stored.get().getAccessedAt().toEpochMilli(), false);
        this.storedToken = this.requestedToken;
        this.version = stored.get().getVersion();
        this.record = stored.get();
    }

    /** {@code HttpServletRequest.changeSessionId}: the session gets a new token; returns its new id */
    String changeId() {
        lookUp();
        if (this.session == null) {
            throw new IllegalStateException("The request has no session whose id could be changed");
        }
        this.session.token(this.service.newToken());
        return this.session.getId();
    }

    /** {@code HttpServletRequest.getRequestedSessionId}: the id (hash) of the cookie's token, null without one */
    String requestedId() {
        return this.service.isToken(this.requestedToken) ? this.service.id(this.requestedToken) : null;
    }

    /** Whether the cookie names the request's current session */
    boolean isRequestedValid() {
        lookUp();
        return this.found && this.session != null && this.session.isValid()
                && this.requestedToken.equals(this.session.token());
    }

    boolean hasRequestedToken() {
        return this.requestedToken != null;
    }

    /** Called by the session when an attribute is set (a value) or removed (null) */
    void changed(String name, Object value) {
        this.changes.put(name, value);
    }

    /** Called by the session when it is invalidated: its row will be deleted */
    void invalidated(StoredSession invalidated) {
        if (invalidated != this.session) {
            return;
        }
        if (this.storedToken != null) {
            this.deletions.add(this.storedToken);
        }
        this.session = null;
        this.storedToken = null;
        this.record = null;
        this.changes.clear();
    }

    /** Whether something is to be written, or a cookie to be sent, before the response may go out */
    boolean isDirty() {
        if (this.broken) {
            return false;
        }
        if (!this.deletions.isEmpty()) {
            return true;
        }
        if (this.session != null && (this.storedToken == null || !this.changes.isEmpty()
                || !this.storedToken.equals(this.session.token()))) {
            return true;
        }
        return this.looked && !Objects.equals(currentToken(), this.browserToken);
    }

    private String currentToken() {
        return this.session == null ? null : this.session.token();
    }

    /**
     * Writes what changed and, unless the response is committed, gives the browser the session's
     * cookie if it does not have it, or clears a cookie that names no session
     *
     * @param touch
     *            whether to move the expiry of an unchanged session forward if it is due (at the end of
     *            the request)
     * @throws SessionServiceException
     *             if the store fails; the rest of the request then has no session
     */
    public void flush(HttpServletResponse response, boolean touch) throws SessionServiceException {
        if (this.broken) {
            return;
        }
        try {
            write(touch);
        } catch (SessionServiceException | RuntimeException e) {
            this.broken = true;
            if (this.session != null) {
                this.session.detach();
                this.session = null;
            }
            throw e;
        }
        if (this.looked && !response.isCommitted()) {
            String token = currentToken();
            if (!Objects.equals(token, this.browserToken)) {
                response.addCookie(cookie(token));
                this.browserToken = token;
            }
        }
    }

    private void write(boolean touch) throws SessionServiceException {
        while (!this.deletions.isEmpty()) {
            this.service.delete(this.deletions.get(0));
            this.deletions.remove(0);
        }
        if (this.session == null) {
            return;
        }
        String token = this.session.token();
        if (this.storedToken == null) {
            this.record = this.service.create(token, SessionAttributes.encode(this.session.attributes()));
            this.storedToken = token;
            this.version = this.record.getVersion();
            this.changes.clear();
        } else if (!this.changes.isEmpty() || !this.storedToken.equals(token)) {
            save(token);
        } else if (touch && this.record != null) {
            this.service.touchIfDue(token, this.record);
            // once per request
            this.record = null;
        }
    }

    /** Writes the changed attributes (and the new token) on the version read, replaying them on a newer one */
    private void save(String token) throws SessionServiceException {
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            String data = SessionAttributes.encode(this.session.attributes());
            if (this.service.save(this.storedToken, this.version, token, data)) {
                this.storedToken = token;
                this.version++;
                this.record = null;
                this.changes.clear();
                return;
            }
            Optional<SessionRecord> newer = this.service.find(this.storedToken);
            if (!newer.isPresent()) {
                if (!this.storedToken.equals(token)) {
                    // a log-in whose old session expired or ended meanwhile: the new one is stored anew
                    this.record = this.service.create(token, data);
                    this.storedToken = token;
                    this.version = this.record.getVersion();
                    this.changes.clear();
                } else {
                    // ended in another request (log-out) or expired: never brought back
                    LOGGER.debug("The session ended while a request changed it; its changes are dropped");
                    this.session.detach();
                    this.session = null;
                    this.storedToken = null;
                    this.changes.clear();
                }
                return;
            }
            Map<String, Object> attributes = SessionAttributes.decode(newer.get().getData());
            for (Map.Entry<String, Object> change : this.changes.entrySet()) {
                if (change.getValue() == null) {
                    attributes.remove(change.getKey());
                } else {
                    attributes.put(change.getKey(), change.getValue());
                }
            }
            this.session.replaceAttributes(attributes);
            this.version = newer.get().getVersion();
        }
        throw new SessionServiceException("The session changed " + ATTEMPTS + " times while a request wrote it");
    }

    /** The session cookie with this token, or one that clears it (null) */
    private Cookie cookie(String token) {
        Cookie cookie = new Cookie(COOKIE, token == null ? "" : token);
        cookie.setPath(this.cookiePath);
        cookie.setHttpOnly(true);
        cookie.setSecure(this.secure);
        cookie.setAttribute("SameSite", "Lax");
        // a session cookie, gone when the browser closes; the store ends the session after the idle timeout
        cookie.setMaxAge(token == null ? 0 : -1);
        return cookie;
    }

    /** Whether this request's session could not be read or written */
    boolean isBroken() {
        return this.broken;
    }

    /** The token of the stored session; for tests */
    String storedToken() {
        return this.storedToken;
    }

    @Override
    public String toString() {
        return "SessionState [looked=" + this.looked + ", session=" + (this.session != null) + ", changes="
                + this.changes.keySet() + "]";
    }
}
