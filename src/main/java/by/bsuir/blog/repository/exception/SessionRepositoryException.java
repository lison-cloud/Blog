package by.bsuir.blog.repository.exception;

public class SessionRepositoryException
        extends RepositoryException {

    private static final long serialVersionUID = 1L;

    public SessionRepositoryException(String message) {
        super(message);
    }

    public SessionRepositoryException(Throwable cause) {
        super(cause);
    }
}
