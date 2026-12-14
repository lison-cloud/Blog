package by.bsuir.blog.mapper.impl;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import by.bsuir.blog.mapper.ConnectionFactory;

/**
 * Opens connections through {@link DriverManager}. The JDBC driver class must have been loaded
 * already (see {@code ConnectionPoolFactory}): a driver inside a web application is not found by
 * the JDK's automatic driver loading.
 */
public class ConnectionFactoryImpl
        implements ConnectionFactory {

    private final String url;
    private final String username;
    private final String password;

    public ConnectionFactoryImpl(String url, String username, String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    @Override
    public Connection connect() throws SQLException {
        return DriverManager.getConnection(this.url, this.username, this.password);
    }

    @Override
    public String toString() {
        // never the password
        return "ConnectionFactoryImpl[" + this.username + " at " + this.url + "]";
    }

}
