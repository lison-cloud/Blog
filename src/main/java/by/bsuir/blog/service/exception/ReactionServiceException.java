package by.bsuir.blog.service.exception;

public class ReactionServiceException
        extends ServiceException {

    private static final long serialVersionUID = 1L;

    public ReactionServiceException(String message) {
        super(message);
    }

    public ReactionServiceException(Throwable cause) {
        super(cause);
    }
}
