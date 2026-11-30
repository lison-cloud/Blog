package by.bsuir.blog.repository.exception;

/**
 * An insert or update was refused because another row already has the same value in a unique column
 * (MySQL error 1062, such as a taken login, post slug, category slug or tag title). Services report
 * it as invalid input rather than as a failure of the database.
 */
public class DuplicateKeyException
    extends RepositoryException {

    public DuplicateKeyException() {
    }

    public DuplicateKeyException(String message) {
        super(message);
    }

    public DuplicateKeyException(Throwable cause) {
        super(cause);
    }

    public DuplicateKeyException(String message, Throwable cause) {
        super(message, cause);
    }

    public DuplicateKeyException(String message, Throwable cause, boolean enableSuppression,
            boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }

}
