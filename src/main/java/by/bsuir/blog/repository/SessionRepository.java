package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.Optional;

import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.repository.exception.SessionRepositoryException;

/**
 * The HTTP sessions ({@code http_session}, C8), keyed by the SHA-256 of their cookie's token (the
 * {@code id} of every method; {@code SessionService} hashes the token). The attributes are a string
 * this layer does not read. Every method is one statement.
 */
public interface SessionRepository {

    /** The session with this id if it expires after {@code now}; empty for an unknown or expired one */
    Optional<SessionRow> find(String id, Timestamp now) throws SessionRepositoryException;

    /** Stores a new session under this id */
    void insert(String id, SessionRow row) throws SessionRepositoryException;

    /**
     * Writes the attributes and dates of the session stored under {@code id} with {@code version},
     * moves it to {@code newId} (the same id if it keeps its own) and adds one to its version, in one
     * statement
     *
     * @return false if no row has that id and version: the session was changed by another request
     *         meanwhile, has expired or was deleted, which {@link #find} tells apart
     */
    boolean update(String id, long version, String newId, String data, Timestamp accessedAt, Timestamp expiresAt)
            throws SessionRepositoryException;

    /** Moves the last access and the expiry of the session forward, leaving its attributes and version */
    void touch(String id, Timestamp accessedAt, Timestamp expiresAt) throws SessionRepositoryException;

    /** Deletes the session; nothing if there is none */
    void delete(String id) throws SessionRepositoryException;

    /**
     * Deletes at most {@code limit} sessions that expired at or before {@code now}, oldest first
     *
     * @return how many were deleted
     */
    int deleteExpired(Timestamp now, int limit) throws SessionRepositoryException;
}
