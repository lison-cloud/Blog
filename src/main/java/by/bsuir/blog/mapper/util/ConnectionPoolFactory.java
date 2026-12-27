package by.bsuir.blog.mapper.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.jdbc.MysqlUrl;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.exception.ConnectionPoolFactoryException;
import by.bsuir.blog.mapper.impl.ConnectionFactoryImpl;
import by.bsuir.blog.mapper.impl.ConnectionPoolImpl;

/**
 * Builds the connection pool from a properties file on the classpath. The keys {@code driver},
 * {@code url}, {@code username} and {@code password} are required; the pool settings have the
 * defaults below. The URL must follow {@link MysqlUrl}'s rules (a MySQL URL with a database and
 * {@code connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8}), or
 * the pool is not built.
 * <p>
 * Any key can be overridden from outside the application by an environment variable named
 * {@code BLOG_DB_} followed by the key in upper case with words separated by underscores, for
 * example {@code BLOG_DB_URL}, {@code BLOG_DB_PASSWORD} or {@code BLOG_DB_MAX_CONNECTIONS}. A
 * variable that is set, even to an empty value, takes precedence over the file. So the file
 * bundled in the WAR holds only local development defaults, and real credentials are given to the
 * server's environment instead.
 */
public class ConnectionPoolFactory {

    private static final Logger LOGGER = LogManager.getLogger(ConnectionPoolFactory.class);

    static final String ENVIRONMENT_PREFIX = "BLOG_DB_";

    /** Every key that is read, and so can be overridden */
    static final List<String> KEYS = Arrays.asList("driver", "url", "username", "password", "initialConnections",
            "maxConnections", "waitIfBusy", "borrowTimeoutMillis", "validationTimeoutSeconds", "maxLifetimeMillis");

    private static final int DEFAULT_INITIAL_CONNECTIONS = 1;
    private static final int DEFAULT_MAX_CONNECTIONS = 10;
    private static final boolean DEFAULT_WAIT_IF_BUSY = true;
    private static final long DEFAULT_BORROW_TIMEOUT_MILLIS = 5000;
    private static final int DEFAULT_VALIDATION_TIMEOUT_SECONDS = 2;
    /** 30 minutes, well below MySQL's default wait_timeout of 8 hours */
    private static final long DEFAULT_MAX_LIFETIME_MILLIS = 1_800_000;

    public static ConnectionPool init(String fileName) throws ConnectionPoolFactoryException {
        Map<String, String> environment = System.getenv();
        Properties prop = settings(fileName, environment);

        String driver = required(prop, "driver");
        String url = required(prop, "url");
        checkUrl(url, environment.containsKey(environmentVariable("url")) ? environmentVariable("url")
                : "url in " + fileName);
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
            throw new ConnectionPoolFactoryException("Invalid pool settings", e);
        }
    }

    /** The settings from the file, with every key that the environment sets replaced */
    static Properties settings(String fileName, Map<String, String> environment)
            throws ConnectionPoolFactoryException {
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

        List<String> overridden = new ArrayList<>();
        for (String key : KEYS) {
            String variable = environmentVariable(key);
            String value = environment.get(variable);
            if (value != null) {
                prop.setProperty(key, value);
                overridden.add(variable);
            }
        }
        if (!overridden.isEmpty()) {
            // names only: the values can be credentials
            LOGGER.info("Database settings taken from the environment: {}", overridden);
        }
        return prop;
    }

    /**
     * Refuses a URL that breaks a rule of {@link MysqlUrl}, above all one without
     * {@code connectionTimeZone=UTC}, {@code forceConnectionTimeZoneToSession=true} or
     * {@code characterEncoding=UTF-8}: the application would start and work, but write every date
     * shifted by a time zone. The message names the parameters and where the URL came from, never
     * the URL's values (it may hold a password).
     *
     * @param url  the effective URL
     * @param name where it came from: {@code BLOG_DB_URL} or {@code url in db.properties}
     */
    static void checkUrl(String url, String name) throws ConnectionPoolFactoryException {
        List<String> problems = MysqlUrl.problems(url, name);
        if (!problems.isEmpty()) {
            throw new ConnectionPoolFactoryException("Refusing the database URL: " + String.join("; ", problems)
                    + " (the application keeps dates in UTC and text in utf8mb4; set " + environmentVariable("url")
                    + " to a URL like the one in db.properties)");
        }
    }

    /** {@code maxConnections} → {@code BLOG_DB_MAX_CONNECTIONS} */
    static String environmentVariable(String key) {
        StringBuilder name = new StringBuilder(ENVIRONMENT_PREFIX);
        for (char c : key.toCharArray()) {
            if (Character.isUpperCase(c)) {
                name.append('_');
            }
            name.append(Character.toUpperCase(c));
        }
        return name.toString();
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
