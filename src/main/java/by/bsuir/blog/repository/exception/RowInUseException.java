package by.bsuir.blog.repository.exception;

/**
 * A delete was refused because other rows still refer to the row (MySQL error 1451, a foreign key
 * with ON DELETE NO ACTION), such as a category that posts use. Services report it as the reason it
 * is, not as a failure of the database.
 */
public class RowInUseException
    extends RepositoryException {

    private static final long serialVersionUID = 1L;

    public RowInUseException(String message, Throwable cause) {
        super(message, cause);
    }

}
