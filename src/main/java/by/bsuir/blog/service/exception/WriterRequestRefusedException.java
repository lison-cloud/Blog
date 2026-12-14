package by.bsuir.blog.service.exception;

/**
 * A request to become a writer that may not be made (see {@code WriterRequestService.ask}); nothing
 * is stored then
 */
public class WriterRequestRefusedException
        extends WriterRequestServiceException {

    private static final long serialVersionUID = 1L;

    /** Why the request was refused */
    public enum Reason {
        /** The account is a writer or an admin already (or is gone) */
        NOT_A_MEMBER,
        /** The member has a request that waits for an admin's decision */
        ALREADY_WAITING
    }

    private final Reason reason;

    public WriterRequestRefusedException(Reason reason) {
        super("writer request refused: " + reason);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
