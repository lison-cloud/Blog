package by.bsuir.blog.service.exception;

public class WriterRequestServiceException
        extends ServiceException {

    private static final long serialVersionUID = 1L;

    public WriterRequestServiceException(String message) {
        super(message);
    }

    public WriterRequestServiceException(Throwable cause) {
        super(cause);
    }
}
