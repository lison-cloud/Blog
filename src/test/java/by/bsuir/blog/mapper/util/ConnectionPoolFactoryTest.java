package by.bsuir.blog.mapper.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.exception.ConnectionPoolFactoryException;

class ConnectionPoolFactoryTest {

    private static final String FILE = "pool-factory-test.properties";

    @Test
    void testEnvironmentVariableNamesFollowTheKeys() {
        assertEquals("BLOG_DB_URL", ConnectionPoolFactory.environmentVariable("url"));
        assertEquals("BLOG_DB_PASSWORD", ConnectionPoolFactory.environmentVariable("password"));
        assertEquals("BLOG_DB_MAX_CONNECTIONS", ConnectionPoolFactory.environmentVariable("maxConnections"));
        assertEquals("BLOG_DB_BORROW_TIMEOUT_MILLIS",
                ConnectionPoolFactory.environmentVariable("borrowTimeoutMillis"));
    }

    @Test
    void testTheFileAppliesWhenTheEnvironmentSetsNothing() throws Exception {
        Properties settings = ConnectionPoolFactory.settings(FILE, Collections.emptyMap());

        assertEquals("jdbc:example://file-host/blog", settings.getProperty("url"));
        assertEquals("file-user", settings.getProperty("username"));
        assertEquals("file-password", settings.getProperty("password"));
        assertNull(settings.getProperty("borrowTimeoutMillis"));
    }

    @Test
    void testTheEnvironmentTakesPrecedenceOverTheFile() throws Exception {
        Map<String, String> environment = new HashMap<>();
        environment.put("BLOG_DB_URL", "jdbc:example://env-host/blog");
        environment.put("BLOG_DB_USERNAME", "env-user");
        environment.put("BLOG_DB_PASSWORD", "");
        environment.put("BLOG_DB_MAX_CONNECTIONS", "3");
        environment.put("BLOG_DB_BORROW_TIMEOUT_MILLIS", "250");
        environment.put("BLOG_DB_UNKNOWN", "ignored");
        environment.put("PATH", "/usr/bin");

        Properties settings = ConnectionPoolFactory.settings(FILE, environment);

        assertEquals("jdbc:example://env-host/blog", settings.getProperty("url"));
        assertEquals("env-user", settings.getProperty("username"));
        assertEquals("", settings.getProperty("password"), "set to empty still overrides");
        assertEquals("3", settings.getProperty("maxConnections"));
        assertEquals("250", settings.getProperty("borrowTimeoutMillis"));
        assertEquals("org.example.Driver", settings.getProperty("driver"));
        assertEquals(6, settings.size());
    }

    @Test
    void testMissingFileIsAClearError() {
        ConnectionPoolFactoryException e = assertThrows(ConnectionPoolFactoryException.class,
                () -> ConnectionPoolFactory.settings("no-such.properties", Collections.emptyMap()));

        assertTrue(e.getMessage().contains("no-such.properties"), e.getMessage());
    }

}
