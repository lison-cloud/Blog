package by.bsuir.blog.service.exception;

/**
 * The user cannot be deleted because they have written posts or comments, which would be left
 * without an author (see {@code UserService.delete}).
 */
public class UserHasContentException
    extends UserServiceException {

    public UserHasContentException() {
    }

    public UserHasContentException(String message) {
        super(message);
    }

    public UserHasContentException(Throwable cause) {
        super(cause);
    }

    public UserHasContentException(String message, Throwable cause) {
        super(message, cause);
    }

    public UserHasContentException(String message, Throwable cause, boolean enableSuppression,
            boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }

}
