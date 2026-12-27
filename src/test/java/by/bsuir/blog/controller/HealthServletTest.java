package by.bsuir.blog.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.health.DatabaseReadiness;
import by.bsuir.blog.health.FakePool;

class HealthServletTest {

    private final FakePool pool = new FakePool();

    private FakeHttpServletResponse get(String path) throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().path(path, null);
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new HealthServlet(new DatabaseReadiness(this.pool)).doGet(request.proxy(), response.proxy());
        assertNull(request.session(), "a health check opens no session");
        assertFalse(response.isErrorSent(), "a health check writes its own answer, not an error page");
        assertEquals("no-store", response.header("Cache-Control"));
        assertEquals("text/plain; charset=UTF-8", response.contentType());
        return response;
    }

    @Test
    void testLiveAnswersWithoutTheDatabase() throws Exception {
        this.pool.reachable(false);

        FakeHttpServletResponse response = get("/health/live");

        assertEquals(HttpServletResponse.SC_OK, response.status());
        assertEquals("live\n", response.body());
        assertEquals(0, this.pool.borrowed());
    }

    @Test
    void testReadyWhenThePoolLendsAConnection() throws Exception {
        FakeHttpServletResponse response = get("/health/ready");

        assertEquals(HttpServletResponse.SC_OK, response.status());
        assertEquals("ready\n", response.body());
        assertEquals(1, this.pool.freed());
    }

    @Test
    void testUnavailableWithoutAStackTraceWhenTheDatabaseCannotBeReached() throws Exception {
        this.pool.reachable(false);

        FakeHttpServletResponse response = get("/health/ready");

        assertEquals(HttpServletResponse.SC_SERVICE_UNAVAILABLE, response.status());
        assertEquals("unavailable\n", response.body());
    }

    @Test
    void testAnUnmappedPathIsNotFound() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().path("/health/other", null);
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        new HealthServlet(new DatabaseReadiness(this.pool)).doGet(request.proxy(), response.proxy());

        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        assertEquals(0, this.pool.borrowed());
    }
}
