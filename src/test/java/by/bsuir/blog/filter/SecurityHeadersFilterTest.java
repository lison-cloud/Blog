package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;

class SecurityHeadersFilterTest {

    private static final String POLICY = "default-src 'self'; img-src 'self' https:; object-src 'none';"
            + " base-uri 'self'; frame-ancestors 'none'; form-action 'self'";

    private final List<String> seenByTheChain = new ArrayList<>();

    private FakeHttpServletResponse run(FakeHttpServletRequest request) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new SecurityHeadersFilter().doFilter(request.proxy(), response.proxy(), (req, res) -> {
            assertSame(request.proxy(), req);
            assertSame(response.proxy(), res);
            // what follows the filter (a redirect, an error, the body) finds the headers already set
            this.seenByTheChain.add(response.header("Content-Security-Policy"));
            ((HttpServletResponse) res).sendError(HttpServletResponse.SC_NOT_FOUND);
        });
        return response;
    }

    @Test
    void testSetsTheHeadersBeforeTheChainRuns() throws Exception {
        FakeHttpServletResponse response = run(FakeHttpServletRequest.get());

        assertEquals(List.of(POLICY), this.seenByTheChain);
        assertEquals(POLICY, response.header("Content-Security-Policy"));
        assertEquals("nosniff", response.header("X-Content-Type-Options"));
        assertEquals("strict-origin-when-cross-origin", response.header("Referrer-Policy"));
        assertEquals("same-origin", response.header("Cross-Origin-Opener-Policy"));
        assertEquals("camera=(), geolocation=(), microphone=()", response.header("Permissions-Policy"));
        assertTrue(response.isErrorSent());
    }

    @Test
    void testSendsNoHstsOverPlainHttp() throws Exception {
        assertNull(run(FakeHttpServletRequest.get()).header("Strict-Transport-Security"));
    }

    @Test
    void testSendsHstsOnASecureRequestWithoutSubdomainsOrPreload() throws Exception {
        FakeHttpServletResponse response = run(FakeHttpServletRequest.get().server("https", "blog.example.org", 443));

        assertEquals("max-age=31536000", response.header("Strict-Transport-Security"));
    }

    @Test
    void testSetsTheSameHeadersOnAnErrorDispatchAndAPost() throws Exception {
        FakeHttpServletResponse error = run(FakeHttpServletRequest.get().dispatcherType(DispatcherType.ERROR)
                .path("/WEB-INF/pages/notFound.jsp", null));
        FakeHttpServletResponse post = run(FakeHttpServletRequest.post());

        assertEquals(POLICY, error.header("Content-Security-Policy"));
        assertEquals(POLICY, post.header("Content-Security-Policy"));
        assertEquals("nosniff", post.header("X-Content-Type-Options"));
    }

    @Test
    void testThePolicyAllowsNoInlineScriptOrStyleAndNoDataAddresses() {
        String policy = SecurityHeadersFilter.CONTENT_SECURITY_POLICY;
        assertEquals(POLICY, policy);
        for (String loose : new String[] { "'unsafe-inline'", "'unsafe-eval'", "data:", "http:", "*" }) {
            assertTrue(!policy.contains(loose), loose);
        }
    }
}
