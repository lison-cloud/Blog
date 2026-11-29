package by.bsuir.blog.view;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Absolute addresses of this application, for what leaves the browser's page: the RSS feed's links
 * and guids. They are built from the request (scheme, host, port, context path), never configured
 * or hardcoded, so they follow whatever address the reader used. Behind a reverse proxy that
 * terminates TLS, the container must be told the original scheme and host (Tomcat's
 * {@code RemoteIpValve}); the application does not read forwarding headers itself.
 */
public final class SiteUrl {

    private SiteUrl() {
    }

    /**
     * The scheme, host, port (left out when it is the scheme's default) and context path, without a
     * trailing slash, e.g. {@code http://localhost:8080/blog}
     */
    public static String base(HttpServletRequest request) {
        String scheme = request.getScheme();
        int port = request.getServerPort();
        boolean defaultPort = port <= 0 || ("http".equals(scheme) && port == 80)
                || ("https".equals(scheme) && port == 443);
        String host = request.getServerName();
        if (host.indexOf(':') >= 0 && !host.startsWith("[")) {
            // an IPv6 literal
            host = "[" + host + "]";
        }
        return scheme + "://" + host + (defaultPort ? "" : ":" + port) + request.getContextPath();
    }
}
