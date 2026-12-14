package by.bsuir.blog.entities;

import java.io.Serializable;
import java.sql.Timestamp;

/**
 * A request to become a writer, as {@code writer_request} stores it: the member who asks (by id), the
 * note, the status ({@code dto.WriterRequest.WAITING}, {@code APPROVED} or {@code DECLINED}), an
 * admin's reason for declining and the dates
 */
public class WriterRequestEntity
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private long userId;
    private String note;
    private String status;
    /** An admin's reason for declining; null for none */
    private String reason;
    private Timestamp createdAt;
    /** When an admin approved or declined it; null while it waits */
    private Timestamp decidedAt;

    public WriterRequestEntity() {
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Timestamp decidedAt) {
        this.decidedAt = decidedAt;
    }
}
