package by.bsuir.blog.mapper;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Opens a new physical database connection. The {@link ConnectionPool} calls it whenever it needs
 * one more connection; tests pass in a factory that returns fake connections.
 */
@FunctionalInterface
public interface ConnectionFactory {

    Connection connect() throws SQLException;

}
