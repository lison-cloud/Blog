package by.bsuir.blog.filter;

import java.io.IOException;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.Application;
import by.bsuir.blog.service.SessionService;
import by.bsuir.blog.service.exception.SessionServiceException;
import by.bsuir.blog.session.SessionRequest;
import by.bsuir.blog.session.SessionResponse;
import by.bsuir.blog.session.SessionState;

/**
 * Gives every request its session from the database ({@link SessionState}, C8) in place of Tomcat's,
 * so that every instance of the application sees the same sessions. It wraps the request, whose
 * {@code getSession} reads the store only when asked and only if the request carries the cookie, and
 * the response, which writes a changed session before anything can reach the browser; at the end of
 * the request it writes what is left and moves the expiry of a session in use forward.
 * <p>
 * {@code web.xml} maps it to every request (REQUEST) and to the error pages (ERROR), after the
 * encoding and Log4j filters and before {@code LocaleFilter}. An error page is dispatched with the
 * request as Tomcat made it, not with this filter's wrapper, so the filter wraps it again with the
 * state it keeps in a request attribute. Forwards and includes keep the wrapper, so they need no
 * mapping.
 */
public class SessionFilter
        implements Filter {

    private static final Logger LOGGER = LogManager.getLogger(SessionFilter.class);

    private SessionService sessionService;

    public SessionFilter() {
    }

    /** A filter over this store, without a ServletContext; for tests */
    public SessionFilter(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    /** Takes the session service from what PersistenceListener built and stored in the ServletContext */
    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        Object attribute = filterConfig.getServletContext().getAttribute(Application.CONTEXT_ATTRIBUTE);
        if (!(attribute instanceof Application)) {
            throw new ServletException("No application in the ServletContext attribute "
                    + Application.CONTEXT_ATTRIBUTE + ": PersistenceListener must be declared in web.xml"
                    + " and must have started without errors");
        }
        this.sessionService = ((Application) attribute).getSessionService();
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;
        SessionState state = SessionState.of(request, this.sessionService);
        try {
            chain.doFilter(new SessionRequest(request, state, response), new SessionResponse(response, state));
        } finally {
            try {
                state.flush(response, true);
            } catch (SessionServiceException | RuntimeException e) {
                // the response has gone out or is an error already; the next request sees the stored session
                LOGGER.error("Failed to write the session at the end of " + request.getMethod() + " "
                        + request.getRequestURI(), e);
            }
        }
    }

    @Override
    public void destroy() {
    }
}
