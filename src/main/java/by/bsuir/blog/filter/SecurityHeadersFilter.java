package by.bsuir.blog.filter;

import java.io.IOException;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Puts the security headers on every response (doc/cloud-plan.md, phase B part 6): pages, redirects,
 * error pages, static files, the feed and the health checks.
 * <p>
 * The headers are set before the rest of the chain runs, so they are on the response before anything
 * can commit it, and set (never added) again when Tomcat dispatches an error page (web.xml maps the
 * filter to REQUEST and ERROR), so one survives {@code sendError} and an exception either way and
 * none is sent twice. It reads no parameter, so it does not disturb {@code EncodingFilter}, which
 * stays the first filter.
 * <ul>
 * <li>{@code Content-Security-Policy} ({@link #CONTENT_SECURITY_POLICY}): scripts, styles, fonts and
 * everything else only from the blog's own origin, and no inline script or style (the views have
 * none, {@code ViewStructureTest}); images also from any {@code https:} address, because a post may
 * show a remote image (the Markdown renderer allows only http, https and relative image addresses,
 * and an {@code http:} one would be mixed content on the HTTPS site anyway); no plugins, no
 * {@code <base>} elsewhere, no framing, forms sent only to the blog. Share links are navigations,
 * which the policy does not restrict. {@code data:} is not allowed: nothing uses it, and the
 * renderer refuses it.</li>
 * <li>{@code Strict-Transport-Security: max-age=31536000} only on a secure request (behind Cloud
 * Run's proxy {@code RemoteIpValve} makes it secure), without {@code includeSubDomains} or
 * {@code preload}, since the parent domain is not the blog's.</li>
 * <li>{@code X-Content-Type-Options: nosniff}, {@code Referrer-Policy: strict-origin-when-cross-origin},
 * {@code Cross-Origin-Opener-Policy: same-origin}, and a {@code Permissions-Policy} that turns off
 * the camera, the microphone and geolocation (not the clipboard, which the "Copy link" button
 * uses).</li>
 * </ul>
 */
public class SecurityHeadersFilter
        implements Filter {

    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; img-src 'self' https:; object-src 'none';"
            + " base-uri 'self'; frame-ancestors 'none'; form-action 'self'";
    static final String STRICT_TRANSPORT_SECURITY = "max-age=31536000";
    static final String REFERRER_POLICY = "strict-origin-when-cross-origin";
    static final String PERMISSIONS_POLICY = "camera=(), geolocation=(), microphone=()";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (response instanceof HttpServletResponse) {
            HttpServletResponse http = (HttpServletResponse) response;
            http.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
            http.setHeader("X-Content-Type-Options", "nosniff");
            http.setHeader("Referrer-Policy", REFERRER_POLICY);
            http.setHeader("Cross-Origin-Opener-Policy", "same-origin");
            http.setHeader("Permissions-Policy", PERMISSIONS_POLICY);
            if (request.isSecure()) {
                http.setHeader("Strict-Transport-Security", STRICT_TRANSPORT_SECURITY);
            }
        }
        chain.doFilter(request, response);
    }
}
