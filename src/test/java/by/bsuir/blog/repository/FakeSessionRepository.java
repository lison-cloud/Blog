package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.repository.exception.SessionRepositoryException;

/**
 * The {@code http_session} table in memory, keyed by id as the primary key is, with the version
 * check of an update and the bounded deletion of expired rows. It counts the statements the SQL
 * would send ({@link #statements()}) and can be made to fail ({@link #failWith}). Synchronized, so
 * that two filters (two "Tomcat instances") or two threads can share one.
 */
public final class FakeSessionRepository
        implements SessionRepository {

    private final Map<String, SessionRow> rows = new LinkedHashMap<>();
    private int statements;
    private SessionRepositoryException failure;

    @Override
    public synchronized Optional<SessionRow> find(String id, Timestamp now) throws SessionRepositoryException {
        statement();
        SessionRow row = this.rows.get(id);
        return row == null || !row.getExpiresAt().after(now) ? Optional.empty() : Optional.of(copy(row));
    }

    @Override
    public synchronized void insert(String id, SessionRow row) throws SessionRepositoryException {
        statement();
        if (this.rows.containsKey(id)) {
            throw new SessionRepositoryException("duplicate key " + id);
        }
        this.rows.put(id, copy(row));
    }

    @Override
    public synchronized boolean update(String id, long version, String newId, String data, Timestamp accessedAt,
            Timestamp expiresAt) throws SessionRepositoryException {
        statement();
        SessionRow row = this.rows.get(id);
        if (row == null || row.getVersion() != version) {
            return false;
        }
        if (!newId.equals(id) && this.rows.containsKey(newId)) {
            throw new SessionRepositoryException("duplicate key " + newId);
        }
        this.rows.remove(id);
        this.rows.put(newId, new SessionRow(data, version + 1, row.getCreatedAt(), accessedAt, expiresAt));
        return true;
    }

    @Override
    public synchronized void touch(String id, Timestamp accessedAt, Timestamp expiresAt)
            throws SessionRepositoryException {
        statement();
        SessionRow row = this.rows.get(id);
        if (row != null) {
            row.setAccessedAt(accessedAt);
            row.setExpiresAt(expiresAt);
        }
    }

    @Override
    public synchronized void delete(String id) throws SessionRepositoryException {
        statement();
        this.rows.remove(id);
    }

    @Override
    public synchronized int deleteExpired(Timestamp now, int limit) throws SessionRepositoryException {
        statement();
        List<Map.Entry<String, SessionRow>> expired = new ArrayList<>();
        for (Map.Entry<String, SessionRow> row : this.rows.entrySet()) {
            if (!row.getValue().getExpiresAt().after(now)) {
                expired.add(row);
            }
        }
        expired.sort(Comparator.comparing(row -> row.getValue().getExpiresAt()));
        int deleted = Math.min(limit, expired.size());
        for (Map.Entry<String, SessionRow> row : expired.subList(0, deleted)) {
            this.rows.remove(row.getKey());
        }
        return deleted;
    }

    private void statement() throws SessionRepositoryException {
        this.statements++;
        if (this.failure != null) {
            throw this.failure;
        }
    }

    private static SessionRow copy(SessionRow row) {
        return new SessionRow(row.getData(), row.getVersion(), row.getCreatedAt(), row.getAccessedAt(),
                row.getExpiresAt());
    }

    /** How many statements were sent since the last call */
    public synchronized int statements() {
        int sent = this.statements;
        this.statements = 0;
        return sent;
    }

    /** The stored row with this id, expired or not; empty if there is none */
    public synchronized Optional<SessionRow> row(String id) {
        return Optional.ofNullable(this.rows.get(id)).map(FakeSessionRepository::copy);
    }

    /** How many rows are stored */
    public synchronized int size() {
        return this.rows.size();
    }

    /** Stores a row as another request or instance would; counts no statement */
    public synchronized void put(String id, SessionRow row) {
        this.rows.put(id, copy(row));
    }

    /** Makes every later statement fail with this; null to stop */
    public synchronized void failWith(SessionRepositoryException failure) {
        this.failure = failure;
    }
}
