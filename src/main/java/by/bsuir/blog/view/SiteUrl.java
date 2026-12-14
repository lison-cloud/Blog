package by.bsuir.blog.view;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Absolute addresses of this application, for what leaves the browser's page: the RSS feed's links
 * and guids, the canonical address and Open Graph tags of every page ({@link PageMeta}) and the
 * share links of a post ({@link ShareLinks}). They are built from the request (scheme, host, port, context path), never configured
 * or hardcoded, so they follow whatever address the reader used. Behind a reverse proxy that
 * terminates TLS, Tomcat's {@code RemoteIpValve} ({@code META-INF/context.xml}) gives the request the
 * browser's scheme and port 443 from the trusted proxy's {@code X-Forwarded-Proto}, and the Host
 * header is the one the browser sent; the application does not read forwarding headers itself.
 */
public final class SiteUrl {

    private SiteUrl() {
    }

    /**
     * The scheme, host, port (left out when it is the scheme's default) and context path, without a
     * trailing slash, e.g. {@code http://localhost:8080/blog}
     */
    public static String base(HttpServletRequest request) {
        return origin(request) + request.getContextPath();
    }

    /**
     * The scheme, host and port (left out when it is the scheme's default), without the context path
     * or a trailing slash, e.g. {@code http://localhost:8080}: what an address that already starts
     * with the context path (a request URI) needs in front of it
     */
    public static String origin(HttpServletRequest request) {
        String scheme = request.getScheme();
        int port = request.getServerPort();
        boolean defaultPort = port <= 0 || ("http".equals(scheme) && port == 80)
                || ("https".equals(scheme) && port == 443);
        String host = request.getServerName();
        if (host.indexOf(':') >= 0 && !host.startsWith("[")) {
            // an IPv6 literal
            host = "[" + host + "]";
        }
        return scheme + "://" + host + (defaultPort ? "" : ":" + port);
    }
}
