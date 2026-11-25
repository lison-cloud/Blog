package by.bsuir.blog.mapper.exception;

/**
 * A query could not be built from what the caller passed in: a null table, object or query, a
 * missing value for a column that is not nullable, an unknown column, and the like. Nothing was sent
 * to the database.
 * <p>
 * It is a {@link MapperException}, so the {@code catch (MapperException e)} blocks around
 * {@code EntityManager} calls handle it like any other mapper failure.
 */
public class InvalidQueryException
        extends MapperException {

    public InvalidQueryException(String message) {
        super(message);
    }

    public InvalidQueryException(String message, Throwable cause) {
        super(message, cause);
    }

}
