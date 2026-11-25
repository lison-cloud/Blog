package by.bsuir.blog.service.exception;

/**
 * The current password given to confirm a change of the account is not the user's password. A
 * {@link ValidationException}, so callers that do not need the reason can treat it as invalid input.
 */
public class WrongPasswordException
    extends ValidationException {

    public WrongPasswordException() {
    }

    public WrongPasswordException(String message) {
        super(message);
    }

    public WrongPasswordException(Throwable cause) {
        super(cause);
    }

    public WrongPasswordException(String message, Throwable cause) {
        super(message, cause);
    }

    public WrongPasswordException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }

}
