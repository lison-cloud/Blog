package by.bsuir.blog.mapper;

import java.sql.Connection;

import by.bsuir.blog.mapper.exception.ConnectionPoolException;

/**
 * Lends database connections. Every connection obtained from {@link #getConnection()} must be
 * handed back exactly once, with {@link #free} if it can be used again or with {@link #discard}
 * if it is broken. Connections are lent in auto-commit mode and must come back in it.
 */
public interface ConnectionPool {

    Connection getConnection() throws ConnectionPoolException;

    /** Hands back a connection that can be lent again */
    void free(Connection connection);

    /**
     * Hands back a connection that must not be lent again, for example after the server dropped it:
     * the pool closes it and stops counting it, so a new one can take its place.
     */
    void discard(Connection connection);

    void closeAll() throws ConnectionPoolException;

}
