package by.bsuir.blog.service.exception;

/**
 * Another account already uses this login. A {@link ValidationException}, so callers that do not
 * need the reason can treat it as invalid input.
 */
public class LoginTakenException
    extends ValidationException {

    public LoginTakenException() {
    }

    public LoginTakenException(String message) {
        super(message);
    }

    public LoginTakenException(Throwable cause) {
        super(cause);
    }

    public LoginTakenException(String message, Throwable cause) {
        super(message, cause);
    }

    public LoginTakenException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }

}
