package by.bsuir.blog.session;

import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpSession;

/**
 * One request's view of a session of the store ({@link SessionState}): its attributes in memory,
 * each change reported to the state, which writes it to the database before the response can reach
 * the browser. A request is handled by one thread, so nothing here is synchronized; two requests of
 * the same session have two of these, and the state merges their changes (see
 * {@link SessionState}).
 * <p>
 * {@link #getId()} is the SHA-256 of the cookie's token, the id the row is stored under, never the
 * token itself, so logging it opens nothing. {@link #setMaxInactiveInterval} is not supported: every
 * session has the store's idle timeout.
 */
final class StoredSession
        implements HttpSession {

    private final SessionState state;
    private final ServletContext context;
    private final long creationTime;
    private final long lastAccessedTime;
    private final boolean isNew;
    private final Map<String, Object> attributes;
    private String token;
    private String id;
    private boolean valid = true;

    StoredSession(SessionState state, ServletContext context, String token, Map<String, Object> attributes,
            long creationTime, long lastAccessedTime, boolean isNew) {
        this.state = state;
        this.context = context;
        this.token = token;
        this.attributes = new LinkedHashMap<>(attributes);
        this.creationTime = creationTime;
        this.lastAccessedTime = lastAccessedTime;
        this.isNew = isNew;
    }

    /** The cookie's token; only the store sees it */
    String token() {
        return this.token;
    }

    /** Gives the session a new token (log-in); the state moves the stored row */
    void token(String newToken) {
        this.token = newToken;
        this.id = null;
    }

    /** The attributes as they are now; for the state, which encodes them */
    Map<String, Object> attributes() {
        return this.attributes;
    }

    /** Takes the attributes of a newer version of the session, on which the state replayed this request's changes */
    void replaceAttributes(Map<String, Object> newer) {
        this.attributes.clear();
        this.attributes.putAll(newer);
    }

    /** Ends this view without telling the state: the session is gone from the store */
    void detach() {
        this.valid = false;
    }

    boolean isValid() {
        return this.valid;
    }

    private void checkValid() {
        if (!this.valid) {
            throw new IllegalStateException("the session has been invalidated");
        }
    }

    @Override
    public long getCreationTime() {
        checkValid();
        return this.creationTime;
    }

    @Override
    public String getId() {
        if (this.id == null) {
            this.id = this.state.id(this.token);
        }
        return this.id;
    }

    @Override
    public long getLastAccessedTime() {
        checkValid();
        return this.lastAccessedTime;
    }

    @Override
    public ServletContext getServletContext() {
        return this.context;
    }

    @Override
    public void setMaxInactiveInterval(int interval) {
        throw new UnsupportedOperationException("every session has the store's idle timeout");
    }

    @Override
    public int getMaxInactiveInterval() {
        return (int) this.state.idleTimeout().getSeconds();
    }

    @Override
    public Object getAttribute(String name) {
        checkValid();
        return this.attributes.get(name);
    }

    @Override
    public Enumeration<String> getAttributeNames() {
        checkValid();
        return Collections.enumeration(this.attributes.keySet());
    }

    /**
     * Keeps the attribute; null removes it
     *
     * @throws IllegalArgumentException
     *             if the store cannot keep it ({@link SessionAttributes#check}): add a codec for it there
     */
    @Override
    public void setAttribute(String name, Object value) {
        checkValid();
        if (value == null) {
            removeAttribute(name);
            return;
        }
        SessionAttributes.check(name, value);
        Object old = this.attributes.put(name, value);
        if (!value.equals(old)) {
            this.state.changed(name, value);
        }
    }

    @Override
    public void removeAttribute(String name) {
        checkValid();
        if (this.attributes.remove(name) != null) {
            this.state.changed(name, null);
        }
    }

    @Override
    public void invalidate() {
        checkValid();
        this.valid = false;
        this.state.invalidated(this);
    }

    @Override
    public boolean isNew() {
        checkValid();
        return this.isNew;
    }

    @Override
    public String toString() {
        return "StoredSession " + getId();
    }
}
