package by.bsuir.blog.controller;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * An {@link HttpServletRequest} to {@code /blog/controller} (or another path) with a method, parameters, request
 * attributes, cookies and an optional {@link FakeHttpSession}; {@code getSession()} creates one if
 * there is none. A forward is recorded instead of performed; the servlet context is null. Any other method throws
 * {@code UnsupportedOperationException}.
 */
public final class FakeHttpServletRequest {

    private final String method;
    /** In the order they were added, as Tomcat keeps the order of the query string */
    private final Map<String, String> parameters = new LinkedHashMap<>();
    private final Map<String, Object> attributes = new HashMap<>();
    private final List<Cookie> cookies = new ArrayList<>();
    private FakeHttpSession session;
    private String scheme = "http";
    private String serverName = "localhost";
    private int serverPort = 8080;
    private String contextPath = "/blog";
    private String servletPath = "/controller";
    private String pathInfo;
    private DispatcherType dispatcherType = DispatcherType.REQUEST;
    private String forwardedTo;
    private ServletRequest forwardedRequest;

    private final HttpServletRequest proxy;

    public FakeHttpServletRequest(String method) {
        this.method = method;
        this.proxy = (HttpServletRequest) Proxy.newProxyInstance(
            FakeHttpServletRequest.class.getClassLoader(), new Class<?>[] { HttpServletRequest.class },
            (proxy, m, args) -> {
                switch (m.getName()) {
                case "getMethod":
                    return this.method;
                case "getParameter":
                    return this.parameters.get(args[0]);
                case "getParameterMap":
                    Map<String, String[]> map = new LinkedHashMap<>();
                    this.parameters.forEach((name, value) -> map.put(name, new String[] { value }));
                    return map;
                case "getAttribute":
                    return this.attributes.get(args[0]);
                case "setAttribute":
                    this.attributes.put((String) args[0], args[1]);
                    return null;
                case "removeAttribute":
                    this.attributes.remove(args[0]);
                    return null;
                case "getCookies":
                    return this.cookies.isEmpty() ? null : this.cookies.toArray(new Cookie[0]);
                case "isSecure":
                    return "https".equals(this.scheme);
                case "getServletContext":
                    return null;
                case "getSession":
                    if (this.session == null || this.session.isInvalidated()) {
                        if (args != null && args.length == 1 && !((Boolean) args[0])) {
                            return null;
                        }
                        this.session = new FakeHttpSession();
                    }
                    return this.session.proxy();
                case "changeSessionId":
                    if (this.session == null) {
                        throw new IllegalStateException("no session");
                    }
                    return this.session.changeId();
                case "getContextPath":
                    return this.contextPath;
                case "getScheme":
                    return this.scheme;
                case "getServerName":
                    return this.serverName;
                case "getServerPort":
                    return this.serverPort;
                case "getRequestURL":
                    return new StringBuffer(this.scheme + "://" + this.serverName + ":" + this.serverPort + this.uri());
                case "getRequestURI":
                    return this.uri();
                case "getServletPath":
                    return this.servletPath;
                case "getPathInfo":
                    return this.pathInfo;
                case "getDispatcherType":
                    return this.dispatcherType;
                case "getQueryString":
                    return this.queryString();
                case "getRequestDispatcher":
                    String path = (String) args[0];
                    return (RequestDispatcher) Proxy.newProxyInstance(FakeHttpServletRequest.class.getClassLoader(),
                            new Class<?>[] { RequestDispatcher.class }, (p, dm, dargs) -> {
                                if ("forward".equals(dm.getName())) {
                                    this.forwardedTo = path;
                                    this.forwardedRequest = (ServletRequest) dargs[0];
                                    return null;
                                }
                                throw new UnsupportedOperationException(dm.getName());
                            });
                case "toString":
                    return "FakeHttpServletRequest " + this.method + " " + this.parameters;
                default:
                    throw new UnsupportedOperationException(m.getName());
                }
            });
    }

    public static FakeHttpServletRequest get() {
        return new FakeHttpServletRequest("GET");
    }

    public static FakeHttpServletRequest post() {
        return new FakeHttpServletRequest("POST");
    }

    /** A cookie the browser sends */
    public FakeHttpServletRequest cookie(String name, String value) {
        this.cookies.add(new Cookie(name, value));
        return this;
    }

    public FakeHttpServletRequest param(String name, String value) {
        this.parameters.put(name, value);
        return this;
    }

    /** The scheme, host and port the request came to; http://localhost:8080 unless set */
    public FakeHttpServletRequest server(String scheme, String serverName, int serverPort) {
        this.scheme = scheme;
        this.serverName = serverName;
        this.serverPort = serverPort;
        return this;
    }

    /** The context path the application is deployed under, "/blog" unless set; "" for the root */
    public FakeHttpServletRequest contextPath(String contextPath) {
        this.contextPath = contextPath;
        return this;
    }

    /**
     * The servlet path and path info the request was mapped with, "/controller" and null unless set;
     * the request URI is the context path followed by both, unencoded
     */
    public FakeHttpServletRequest path(String servletPath, String pathInfo) {
        this.servletPath = servletPath;
        this.pathInfo = pathInfo;
        return this;
    }

    /** How the request reached the servlet, REQUEST unless set */
    public FakeHttpServletRequest dispatcherType(DispatcherType dispatcherType) {
        this.dispatcherType = dispatcherType;
        return this;
    }

    public FakeHttpServletRequest session(FakeHttpSession session) {
        this.session = session;
        return this;
    }

    public HttpServletRequest proxy() {
        return this.proxy;
    }

    /** The session, created by the code under test if it called getSession(); null if none */
    public FakeHttpSession session() {
        return this.session;
    }

    public Object attribute(String name) {
        return this.attributes.get(name);
    }

    /** The path the request was forwarded to; null if it was not */
    public String forwardedTo() {
        return this.forwardedTo;
    }

    /** The request that was forwarded, possibly a wrapper of this one; null if none was */
    public ServletRequest forwardedRequest() {
        return this.forwardedRequest;
    }

    private String uri() {
        return this.contextPath + this.servletPath + (this.pathInfo == null ? "" : this.pathInfo);
    }

    /** The parameters as a query string, in no particular order, without encoding */
    private String queryString() {
        if (this.parameters.isEmpty()) {
            return null;
        }
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> parameter : this.parameters.entrySet()) {
            if (query.length() > 0) {
                query.append('&');
            }
            query.append(parameter.getKey()).append('=').append(parameter.getValue());
        }
        return query.toString();
    }

}
