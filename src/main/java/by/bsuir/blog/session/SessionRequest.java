package by.bsuir.blog.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * The request as the application sees it: its session comes from the store ({@link SessionState}),
 * not from Tomcat. Forwards (the router's to the controller, the controller's to a page) and includes
 * pass this wrapper on, so they see the same session; the error page's dispatch is wrapped again with
 * the same state.
 */
public final class SessionRequest
        extends HttpServletRequestWrapper {

    private final SessionState state;
    /** The response as Tomcat gave it, to know whether it is committed */
    private final HttpServletResponse response;

    public SessionRequest(HttpServletRequest request, SessionState state, HttpServletResponse response) {
        super(request);
        this.state = state;
        this.response = response;
    }

    @Override
    public HttpSession getSession(boolean create) {
        return this.state.getSession(create, this.response);
    }

    @Override
    public HttpSession getSession() {
        return getSession(true);
    }

    @Override
    public String changeSessionId() {
        return this.state.changeId();
    }

    @Override
    public String getRequestedSessionId() {
        return this.state.requestedId();
    }

    @Override
    public boolean isRequestedSessionIdValid() {
        return this.state.isRequestedValid();
    }

    @Override
    public boolean isRequestedSessionIdFromCookie() {
        return this.state.hasRequestedToken();
    }

    @Override
    public boolean isRequestedSessionIdFromURL() {
        return false;
    }
}
