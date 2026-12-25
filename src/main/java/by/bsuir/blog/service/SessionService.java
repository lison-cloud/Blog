package by.bsuir.blog.service;

import java.time.Duration;
import java.util.Optional;

import by.bsuir.blog.dto.SessionRecord;
import by.bsuir.blog.service.exception.SessionServiceException;

/**
 * The HTTP sessions stored in the database (C8), which every Tomcat instance shares. A session is
 * named by its token, the random value of the cookie ({@link #newToken}); the database knows only the
 * token's SHA-256 ({@link #id}), so neither a copy of the table nor the log can open a session. The
 * attributes are a string in the encoding of {@code session.SessionAttributes}, which this service
 * does not read.
 * <p>
 * A session expires {@link #idleTimeout()} after its last access. The last access is written when the
 * attributes are, and otherwise at most once per {@link #TOUCH_INTERVAL} ({@link #touchIfDue}), so a
 * request that changes nothing usually costs one SELECT. Expired sessions are never read, and they
 * are deleted, at most {@link #EXPIRED_PER_CREATION} at a time, whenever a session is created: no
 * background thread, which Cloud Run would not give CPU between requests.
 */
public interface SessionService {

    /** How far behind the real last access the stored one may be before a request writes it */
    Duration TOUCH_INTERVAL = Duration.ofSeconds(60);

    /** The most expired sessions deleted when one is created */
    int EXPIRED_PER_CREATION = 100;

    /** How long a session lives after its last access */
    Duration idleTimeout();

    /** A new token: 32 random bytes from {@code SecureRandom}, base64url without padding (43 characters) */
    String newToken();

    /**
     * Whether the value can be a token (43 base64url characters); a cookie that cannot be one is no
     * session, and looking it up costs no query
     */
    boolean isToken(String value);

    /** The id the session of this token is stored under: its SHA-256 in lower-case hexadecimal */
    String id(String token);

    /** The session of this token if it exists and has not expired; empty, without a query, for a value that is no token */
    Optional<SessionRecord> find(String token) throws SessionServiceException;

    /**
     * Stores a new session with these attributes, created and accessed now, and deletes some expired
     * ones (see above)
     *
     * @return the stored session
     */
    SessionRecord create(String token, String data) throws SessionServiceException;

    /**
     * Writes the attributes of the session of {@code token} if it still has {@code version}, moves it
     * to {@code newToken} (the same token if it keeps its own; log-in gives it a new one) and its
     * expiry forward, in one statement
     *
     * @return false if the session has changed since that version was read, has expired or was
     *         deleted; {@link #find} tells which
     */
    boolean save(String token, long version, String newToken, String data) throws SessionServiceException;

    /**
     * Moves the session's last access and expiry forward if the stored access is at least
     * {@link #TOUCH_INTERVAL} old
     *
     * @return whether it was written
     */
    boolean touchIfDue(String token, SessionRecord session) throws SessionServiceException;

    /** Deletes the session (log-out); nothing if there is none */
    void delete(String token) throws SessionServiceException;
}
