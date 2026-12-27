package by.bsuir.blog.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ServerSocket;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.health.DatabaseReadiness;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.impl.ConnectionFactoryImpl;
import by.bsuir.blog.mapper.impl.ConnectionPoolImpl;
import by.bsuir.blog.repository.IntegrationDatabase;

/** The readiness check against MySQL, and against a port where no database listens */
class HealthServletIT {

    private IntegrationDatabase db;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.db.statements();
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private static FakeHttpServletResponse ready(ConnectionPool pool) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new HealthServlet(new DatabaseReadiness(pool)).doGet(FakeHttpServletRequest.get().path(HealthServlet.READY, null)
                .proxy(), response.proxy());
        return response;
    }

    @Test
    void testReadyWhenTheDatabaseAnswersWithoutSendingAStatement() throws Exception {
        FakeHttpServletResponse response = ready(this.db.pool());

        assertEquals(HttpServletResponse.SC_OK, response.status());
        assertEquals("ready\n", response.body());
        assertEquals(0, this.db.statements(), "borrowing is the check; no query is sent");
    }

    @Test
    void testStillReadyAfterTheServerDroppedTheIdleConnection() throws Exception {
        long id;
        Connection connection = this.db.pool().getConnection();
        try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery("SELECT CONNECTION_ID()")) {
            rs.next();
            id = rs.getLong(1);
        } finally {
            this.db.pool().free(connection);
        }
        try (Connection root = IntegrationDatabase.root(); Statement st = root.createStatement()) {
            st.execute("KILL " + id);
        }

        assertEquals(HttpServletResponse.SC_OK, ready(this.db.pool()).status());
    }

    @Test
    void testUnavailableQuicklyWhenNoDatabaseListens() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        String url = IntegrationDatabase.jdbcUrl("blog").replaceFirst(":\\d+/", ":" + port + "/")
                + "&connectTimeout=5000";
        ConnectionPoolImpl closed = new ConnectionPoolImpl(new ConnectionFactoryImpl(url, "blog", "blog-dev"),
                0, 4, true, 5000, 2, 0);
        try {
            long start = System.nanoTime();
            FakeHttpServletResponse response = ready(closed);
            long millis = (System.nanoTime() - start) / 1_000_000;

            assertEquals(HttpServletResponse.SC_SERVICE_UNAVAILABLE, response.status());
            assertEquals("unavailable\n", response.body());
            assertTrue(millis < 3000, "a refused connection is reported at once, not after a timeout: " + millis + " ms");
        } finally {
            closed.closeAll();
        }
    }
}
