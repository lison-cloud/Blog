package by.bsuir.blog.controller;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

/**
 * An {@link HttpServletResponse} that records the status, an error sent, a redirect and headers.
 * Any other method throws {@code UnsupportedOperationException}.
 */
public final class FakeHttpServletResponse {

    private int status = HttpServletResponse.SC_OK;
    private boolean errorSent;
    private String redirectedTo;
    private final Map<String, String> headers = new HashMap<>();

    private final HttpServletResponse proxy = (HttpServletResponse) Proxy.newProxyInstance(
            FakeHttpServletResponse.class.getClassLoader(), new Class<?>[] { HttpServletResponse.class },
            (proxy, method, args) -> {
                switch (method.getName()) {
                case "setStatus":
                    this.status = (Integer) args[0];
                    return null;
                case "sendError":
                    this.status = (Integer) args[0];
                    this.errorSent = true;
                    return null;
                case "sendRedirect":
                    this.status = HttpServletResponse.SC_FOUND;
                    this.redirectedTo = (String) args[0];
                    return null;
                case "setHeader":
                    this.headers.put((String) args[0], (String) args[1]);
                    return null;
                case "isCommitted":
                    return this.errorSent || this.redirectedTo != null;
                case "toString":
                    return "FakeHttpServletResponse " + this.status;
                default:
                    throw new UnsupportedOperationException(method.getName());
                }
            });

    public HttpServletResponse proxy() {
        return this.proxy;
    }

    public int status() {
        return this.status;
    }

    /** True if sendError was called: the container then shows the error page mapped to the status */
    public boolean isErrorSent() {
        return this.errorSent;
    }

    public String redirectedTo() {
        return this.redirectedTo;
    }

    public String header(String name) {
        return this.headers.get(name);
    }

}
