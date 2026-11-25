package by.bsuir.blog.service.exception;

/**
 * Another post already has this title (p_title is unique, without case). A {@link ValidationException}, so callers that do not
 * need the reason can treat it as invalid input.
 */
public class TitleTakenException
    extends ValidationException {

    public TitleTakenException() {
    }

    public TitleTakenException(String message) {
        super(message);
    }

    public TitleTakenException(Throwable cause) {
        super(cause);
    }

    public TitleTakenException(String message, Throwable cause) {
        super(message, cause);
    }

    public TitleTakenException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }

}
