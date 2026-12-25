package by.bsuir.blog.repository.impl;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Optional;

import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.repository.SessionRepository;
import by.bsuir.blog.repository.exception.SessionRepositoryException;

/**
 * The sessions in raw SQL: their id is a hash, not a generated number, and an update must check the
 * version and may change the id, which no criteria query of the mapper expresses. Every lookup is in
 * the primary key or, for the deletion of expired rows, the index on {@code hs_expiresAt}.
 */
public class SessionRepositoryImpl
        implements SessionRepository {

    private final EntityManager entityManager;
    private final Table sessionTable;

    public SessionRepositoryImpl(EntityManager entityManager, Metadata metadata) {
        this.entityManager = entityManager;
        this.sessionTable = metadata.entityTable(SessionRow.class);
    }

    @Override
    public Optional<SessionRow> find(String id, Timestamp now) throws SessionRepositoryException {
        try {
            SessionRow row = this.entityManager.<SessionRow>createQuery(
                    "SELECT hs_data, hs_version, hs_createdAt, hs_accessedAt, hs_expiresAt FROM http_session"
                            + " WHERE hs_id = ? AND hs_expiresAt > ?;",
                    Arrays.<Object>asList(id, now), this.sessionTable).getSingleResult();
            return Optional.ofNullable(row);
        } catch (MapperException e) {
            throw new SessionRepositoryException(e);
        }
    }

    @Override
    public void insert(String id, SessionRow row) throws SessionRepositoryException {
        try {
            this.entityManager.createQuery("INSERT INTO http_session(hs_id, hs_data, hs_version, hs_createdAt,"
                    + " hs_accessedAt, hs_expiresAt) VALUES (?, ?, ?, ?, ?, ?);", Arrays.<Object>asList(id,
                            row.getData(), row.getVersion(), row.getCreatedAt(), row.getAccessedAt(),
                            row.getExpiresAt()));
        } catch (MapperException e) {
            throw new SessionRepositoryException(e);
        }
    }

    @Override
    public boolean update(String id, long version, String newId, String data, Timestamp accessedAt,
            Timestamp expiresAt) throws SessionRepositoryException {
        try {
            return this.entityManager.createQuery("UPDATE http_session SET hs_id = ?, hs_data = ?,"
                    + " hs_version = hs_version + 1, hs_accessedAt = ?, hs_expiresAt = ?"
                    + " WHERE hs_id = ? AND hs_version = ?;",
                    Arrays.<Object>asList(newId, data, accessedAt, expiresAt, id, version)).updatedRows() == 1;
        } catch (MapperException e) {
            throw new SessionRepositoryException(e);
        }
    }

    @Override
    public void touch(String id, Timestamp accessedAt, Timestamp expiresAt) throws SessionRepositoryException {
        try {
            this.entityManager.createQuery("UPDATE http_session SET hs_accessedAt = ?, hs_expiresAt = ?"
                    + " WHERE hs_id = ?;", Arrays.<Object>asList(accessedAt, expiresAt, id));
        } catch (MapperException e) {
            throw new SessionRepositoryException(e);
        }
    }

    @Override
    public void delete(String id) throws SessionRepositoryException {
        try {
            this.entityManager.createQuery("DELETE FROM http_session WHERE hs_id = ?;", id);
        } catch (MapperException e) {
            throw new SessionRepositoryException(e);
        }
    }

    @Override
    public int deleteExpired(Timestamp now, int limit) throws SessionRepositoryException {
        try {
            return this.entityManager.createQuery("DELETE FROM http_session WHERE hs_expiresAt <= ?"
                    + " ORDER BY hs_expiresAt LIMIT ?;", Arrays.<Object>asList(now, limit)).updatedRows();
        } catch (MapperException e) {
            throw new SessionRepositoryException(e);
        }
    }
}
