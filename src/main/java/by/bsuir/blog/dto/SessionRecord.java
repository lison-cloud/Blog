package by.bsuir.blog.dto;

import java.time.Instant;

/**
 * A stored HTTP session as {@code SessionService} gives it: the encoded attributes, their version and
 * the session's dates (UTC). Immutable.
 */
public final class SessionRecord {

    private final String data;
    private final long version;
    private final Instant createdAt;
    private final Instant accessedAt;

    public SessionRecord(String data, long version, Instant createdAt, Instant accessedAt) {
        this.data = data;
        this.version = version;
        this.createdAt = createdAt;
        this.accessedAt = accessedAt;
    }

    /** The attributes in the store's encoding ({@code session.SessionAttributes}) */
    public String getData() {
        return data;
    }

    /** One more at every write of the attributes; a write names the version it read */
    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** The last access the store recorded, at most {@code SessionService.TOUCH_INTERVAL} behind the real one */
    public Instant getAccessedAt() {
        return accessedAt;
    }
}
