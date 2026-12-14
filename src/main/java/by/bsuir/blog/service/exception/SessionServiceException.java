package by.bsuir.blog.service.exception;

public class SessionServiceException
        extends ServiceException {

    private static final long serialVersionUID = 1L;

    public SessionServiceException(String message) {
        super(message);
    }

    public SessionServiceException(Throwable cause) {
        super(cause);
    }
}
