package by.bsuir.blog.repository.exception;

public class ReactionRepositoryException
        extends RepositoryException {

    private static final long serialVersionUID = 1L;

    public ReactionRepositoryException(String message) {
        super(message);
    }

    public ReactionRepositoryException(Throwable cause) {
        super(cause);
    }
}
