package by.bsuir.blog.filter;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;

/**
 * Lets browsers and Cloud CDN keep the static files for a day (doc/cloud-plan.md, C15 and phase B
 * part 7): web.xml maps it to {@code /css/*}, {@code /js/*} and {@code /fonts/*} only, and it sends
 * {@link #CACHE_CONTROL} on a GET or HEAD answered with 200, 206 or 304. An error (a missing file is
 * Tomcat's 404 page) gets nothing, so it is never cached, and pages, redirects, the feed, the
 * sitemap, robots.txt and the health checks never pass it: pages vary by {@code ?lang} and by the
 * member, so they must never be cached publicly. The static files open no session, so none carries a
 * cookie.
 * <p>
 * The header is decided when the default servlet starts the body (it has set the status by then) or,
 * for a body-less answer such as 304, when it returns; {@code sendError} and {@code sendRedirect}
 * decide against it. Tomcat's {@code ExpiresFilter} is not used: it writes {@code max-age} and an
 * {@code Expires} header but cannot write {@code public}, which Cloud CDN's {@code USE_ORIGIN_HEADERS}
 * looks for, and a {@code Cache-Control: public} set in front of it would stay on a 404.
 * <p>
 * A day is the longest that is safe while the file names carry no version: after a deploy a reader
 * may see the old CSS or script for up to a day. A longer {@code max-age} needs versioned names
 * ({@code main.3f2a.css}, or a query string the views add).
 */
public class StaticCacheFilter
        implements Filter {

    static final String CACHE_CONTROL = "public, max-age=86400";

    private static final Set<Integer> CACHEABLE = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            HttpServletResponse.SC_OK, HttpServletResponse.SC_PARTIAL_CONTENT, HttpServletResponse.SC_NOT_MODIFIED)));

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!(request instanceof HttpServletRequest) || !(response instanceof HttpServletResponse)) {
            chain.doFilter(request, response);
            return;
        }
        String method = ((HttpServletRequest) request).getMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            chain.doFilter(request, response);
            return;
        }
        CachedResponse cached = new CachedResponse((HttpServletResponse) response);
        chain.doFilter(request, cached);
        cached.decide();
    }

    /** Sets the header, or decides against it, once: before the body starts or at the end */
    private static final class CachedResponse
            extends HttpServletResponseWrapper {

        private boolean decided;

        CachedResponse(HttpServletResponse response) {
            super(response);
        }

        void decide() {
            if (this.decided) {
                return;
            }
            this.decided = true;
            if (!isCommitted() && CACHEABLE.contains(getStatus())) {
                setHeader("Cache-Control", CACHE_CONTROL);
            }
        }

        @Override
        public ServletOutputStream getOutputStream() throws IOException {
            decide();
            return super.getOutputStream();
        }

        @Override
        public PrintWriter getWriter() throws IOException {
            decide();
            return super.getWriter();
        }

        @Override
        public void flushBuffer() throws IOException {
            decide();
            super.flushBuffer();
        }

        @Override
        public void sendError(int sc) throws IOException {
            this.decided = true;
            super.sendError(sc);
        }

        @Override
        public void sendError(int sc, String msg) throws IOException {
            this.decided = true;
            super.sendError(sc, msg);
        }

        @Override
        public void sendRedirect(String location) throws IOException {
            this.decided = true;
            super.sendRedirect(location);
        }
    }
}
