package by.bsuir.blog.controller;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletResponse;

/**
 * An {@link HttpServletResponse} that records the status, an error sent, a redirect, headers, the
 * content type and what is written through {@code getWriter()}.
 * Any other method throws {@code UnsupportedOperationException}.
 */
public final class FakeHttpServletResponse {

    private int status = HttpServletResponse.SC_OK;
    private boolean errorSent;
    private String redirectedTo;
    private final Map<String, String> headers = new HashMap<>();
    private String contentType;
    private final StringWriter body = new StringWriter();
    private final PrintWriter writer = new PrintWriter(this.body);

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
                case "getStatus":
                    return this.status;
                case "getContentType":
                    return this.contentType;
                case "setContentType":
                    this.contentType = (String) args[0];
                    return null;
                case "getWriter":
                    return this.writer;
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

    public String contentType() {
        return this.contentType;
    }

    /** What was written through getWriter() */
    public String body() {
        this.writer.flush();
        return this.body.toString();
    }

    public String header(String name) {
        return this.headers.get(name);
    }

}
