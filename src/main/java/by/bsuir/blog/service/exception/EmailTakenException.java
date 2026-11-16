package by.bsuir.blog.service.exception;

/**
 * Another account already uses this email address. A {@link ValidationException}, so callers that do not
 * need the reason can treat it as invalid input.
 */
public class EmailTakenException
    extends ValidationException {

    public EmailTakenException() {
    }

    public EmailTakenException(String message) {
        super(message);
    }

    public EmailTakenException(Throwable cause) {
        super(cause);
    }

    public EmailTakenException(String message, Throwable cause) {
        super(message, cause);
    }

    public EmailTakenException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }

}
