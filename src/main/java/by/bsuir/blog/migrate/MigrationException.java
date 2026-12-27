package by.bsuir.blog.migrate;

/**
 * The migration runner refused to run or failed: a setting is missing, an applied script was
 * changed, a script failed, the lock was not free. The message says what happened and what to do;
 * {@link Migrate} logs it and exits with a non-zero status.
 */
public class MigrationException
        extends Exception {

    private static final long serialVersionUID = 1L;

    public MigrationException(String message) {
        super(message);
    }

    public MigrationException(String message, Throwable cause) {
        super(message, cause);
    }

}
