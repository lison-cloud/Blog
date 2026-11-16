package by.bsuir.blog.mapper.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.exception.ConnectionPoolFactoryException;
import by.bsuir.blog.mapper.impl.ConnectionFactoryImpl;
import by.bsuir.blog.mapper.impl.ConnectionPoolImpl;

/**
 * Builds the connection pool from a properties file on the classpath. The keys {@code driver},
 * {@code url}, {@code username} and {@code password} are required; the pool settings have the
 * defaults below.
 */
public class ConnectionPoolFactory {

    private static final int DEFAULT_INITIAL_CONNECTIONS = 1;
    private static final int DEFAULT_MAX_CONNECTIONS = 10;
    private static final boolean DEFAULT_WAIT_IF_BUSY = true;
    private static final long DEFAULT_BORROW_TIMEOUT_MILLIS = 5000;
    private static final int DEFAULT_VALIDATION_TIMEOUT_SECONDS = 2;
    /** 30 minutes, well below MySQL's default wait_timeout of 8 hours */
    private static final long DEFAULT_MAX_LIFETIME_MILLIS = 1_800_000;

    public static ConnectionPool init(String fileName) throws ConnectionPoolFactoryException {
        if (fileName == null) {
            throw new ConnectionPoolFactoryException("filename to property file is null");
        }
        Properties prop = new Properties();
        try (InputStream input = resource(fileName)) {
            if (input == null) {
                throw new ConnectionPoolFactoryException(fileName + " is not on the classpath");
            }
            prop.load(input);
        } catch (IOException e) {
            throw new ConnectionPoolFactoryException("Cannot read " + fileName, e);
        }

        String driver = required(prop, "driver");
        String url = required(prop, "url");
        String username = required(prop, "username");
        String password = required(prop, "password");

        int initialConnections = (int) number(prop, "initialConnections", DEFAULT_INITIAL_CONNECTIONS);
        int maxConnections = (int) number(prop, "maxConnections", DEFAULT_MAX_CONNECTIONS);
        String waitIfBusy = prop.getProperty("waitIfBusy");
        boolean wait = waitIfBusy == null ? DEFAULT_WAIT_IF_BUSY : Boolean.parseBoolean(waitIfBusy.trim());
        long borrowTimeoutMillis = number(prop, "borrowTimeoutMillis", DEFAULT_BORROW_TIMEOUT_MILLIS);
        int validationTimeoutSeconds = (int) number(prop, "validationTimeoutSeconds",
                DEFAULT_VALIDATION_TIMEOUT_SECONDS);
        long maxLifetimeMillis = number(prop, "maxLifetimeMillis", DEFAULT_MAX_LIFETIME_MILLIS);

        try {
            // A driver inside WEB-INF/lib is not registered by the JDK's automatic driver loading,
            // so it is loaded (and registers itself with DriverManager) here, once.
            Class.forName(driver);
        } catch (ClassNotFoundException e) {
            throw new ConnectionPoolFactoryException("Cannot find the JDBC driver class " + driver, e);
        }

        try {
            return new ConnectionPoolImpl(new ConnectionFactoryImpl(url, username, password),
                    initialConnections, maxConnections, wait, borrowTimeoutMillis, validationTimeoutSeconds,
                    maxLifetimeMillis);
        } catch (IllegalArgumentException e) {
            throw new ConnectionPoolFactoryException("Invalid pool settings in " + fileName, e);
        }
    }

    private static String required(Properties prop, String key) throws ConnectionPoolFactoryException {
        String value = prop.getProperty(key);
        if (value == null) {
            throw new ConnectionPoolFactoryException("No value for " + key);
        }
        return value;
    }

    private static long number(Properties prop, String key, long defaultValue)
            throws ConnectionPoolFactoryException {
        String value = prop.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            throw new ConnectionPoolFactoryException(key + " is not a number: " + value, e);
        }
    }

    private static InputStream resource(String name) {
        return ConnectionPoolFactory.class.getClassLoader().getResourceAsStream(name);
    }
}
