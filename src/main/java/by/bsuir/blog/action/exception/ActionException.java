package by.bsuir.blog.action.exception;

/**
 * An action could not handle the request because a layer below failed. The controller logs it
 * and answers with the error page.
 */
public class ActionException
        extends Exception {

    public ActionException() {
    }

    public ActionException(String message) {
        super(message);
    }

    public ActionException(Throwable cause) {
        super(cause);
    }

    public ActionException(String message, Throwable cause) {
        super(message, cause);
    }

    public ActionException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }

}
