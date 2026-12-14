package by.bsuir.blog.entities;

import java.sql.Timestamp;

/**
 * A stored HTTP session as the store reads it ({@code http_session} without its id, which the reader
 * already knows): the encoded attributes, their version and the session's dates, in UTC
 */
public class SessionRow {

    private String data;
    private long version;
    private Timestamp createdAt;
    private Timestamp accessedAt;
    private Timestamp expiresAt;

    public SessionRow() {
    }

    public SessionRow(String data, long version, Timestamp createdAt, Timestamp accessedAt, Timestamp expiresAt) {
        this.data = data;
        this.version = version;
        this.createdAt = createdAt;
        this.accessedAt = accessedAt;
        this.expiresAt = expiresAt;
    }

    /** The attributes in the store's encoding ({@code session.SessionAttributes}) */
    public String getData() {
        return data;
    }

    public void setData(String data) {
        this.data = data;
    }

    /** One more at every write of the attributes */
    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getAccessedAt() {
        return accessedAt;
    }

    public void setAccessedAt(Timestamp accessedAt) {
        this.accessedAt = accessedAt;
    }

    public Timestamp getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Timestamp expiresAt) {
        this.expiresAt = expiresAt;
    }
}
