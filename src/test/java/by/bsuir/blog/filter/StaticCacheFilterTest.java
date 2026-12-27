package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;

/** The chains below do what Tomcat's default servlet does for a static file */
class StaticCacheFilterTest {

    private static final String CACHE_CONTROL = "public, max-age=86400";

    private static FakeHttpServletResponse run(FakeHttpServletRequest request, FilterChain chain) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new StaticCacheFilter().doFilter(request.proxy(), response.proxy(), chain);
        return response;
    }

    private static FakeHttpServletRequest file(String method) {
        return new FakeHttpServletRequest(method).path("/css", "/main.css");
    }

    @Test
    void testAFileSentWithItsBodyMayBeCachedForADayByAnyone() throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new StaticCacheFilter().doFilter(file("GET").proxy(), response.proxy(), (req, res) -> {
            res.getWriter().write("body { }");
            // a large file commits the response while it is written: the header must be set by then
            response.commit();
        });

        assertEquals(CACHE_CONTROL, response.header("Cache-Control"));
        assertEquals("body { }", response.body());
    }

    @Test
    void testANotModifiedAnswerRenewsTheTime() throws Exception {
        FakeHttpServletResponse response = run(file("GET"),
                (req, res) -> ((HttpServletResponse) res).setStatus(HttpServletResponse.SC_NOT_MODIFIED));

        assertEquals(CACHE_CONTROL, response.header("Cache-Control"));
    }

    @Test
    void testAHeadRequestGetsTheHeaderToo() throws Exception {
        assertEquals(CACHE_CONTROL, run(file("HEAD"), (req, res) -> { }).header("Cache-Control"));
    }

    @Test
    void testAMissingFileIsNeverCached() throws Exception {
        FakeHttpServletResponse response = run(file("GET"),
                (req, res) -> ((HttpServletResponse) res).sendError(HttpServletResponse.SC_NOT_FOUND));

        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        assertNull(response.header("Cache-Control"));
    }

    @Test
    void testAnErrorStatusSetBeforeTheBodyIsNotCached() throws Exception {
        FakeHttpServletResponse response = run(file("GET"), (req, res) -> {
            ((HttpServletResponse) res).setStatus(HttpServletResponse.SC_PRECONDITION_FAILED);
            res.getWriter().write("x");
        });

        assertNull(response.header("Cache-Control"));
    }

    @Test
    void testARedirectIsNotCached() throws Exception {
        assertNull(run(file("GET"), (req, res) -> ((HttpServletResponse) res).sendRedirect("/blog/css/"))
                .header("Cache-Control"));
    }

    @Test
    void testOtherMethodsPassUnchanged() throws Exception {
        FakeHttpServletRequest request = file("POST");
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new StaticCacheFilter().doFilter(request.proxy(), response.proxy(), (req, res) -> {
            assertSame(response.proxy(), res);
            res.getWriter().write("x");
        });

        assertNull(response.header("Cache-Control"));
    }
}
