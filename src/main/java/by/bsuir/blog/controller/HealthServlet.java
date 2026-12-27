package by.bsuir.blog.controller;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.Application;
import by.bsuir.blog.health.DatabaseReadiness;

/**
 * The health checks Cloud Run's probes and the uptime check ask (doc/cloud-plan.md, phase B part 5),
 * mapped in web.xml to exactly {@link #LIVE} and {@link #READY}:
 * <ul>
 * <li>{@code /health/live} (liveness): 200 {@code live}, at once and without the database, so a
 * database outage does not get instances restarted (they show the 500 page and recover by
 * themselves);</li>
 * <li>{@code /health/ready} (startup probe, uptime check): 200 {@code ready} if the pool lends a
 * connection ({@link DatabaseReadiness}), else 503 {@code unavailable}, with no stack trace.</li>
 * </ul>
 * Both answer GET and HEAD with a short plain text and {@code Cache-Control: no-store}. They do not go
 * through the controller, the access check, the session filter or the locale filter, so they never
 * open a session, and they write their status themselves rather than through an error page.
 */
public class HealthServlet
        extends HttpServlet {

    /** The servlet paths web.xml maps to this servlet */
    public static final String LIVE = "/health/live";
    public static final String READY = "/health/ready";

    static final String CONTENT_TYPE = "text/plain; charset=UTF-8";

    private DatabaseReadiness readiness;

    public HealthServlet() {
    }

    /** A servlet over this check, without a ServletContext; for tests */
    HealthServlet(DatabaseReadiness readiness) {
        this.readiness = readiness;
    }

    /** Takes the readiness check from what PersistenceListener built, as the controller does */
    @Override
    public void init() throws ServletException {
        super.init();
        Object attribute = getServletContext().getAttribute(Application.CONTEXT_ATTRIBUTE);
        if (!(attribute instanceof Application)) {
            throw new ServletException("No application in the ServletContext attribute "
                    + Application.CONTEXT_ATTRIBUTE + ": PersistenceListener must be declared in web.xml"
                    + " and must have started without errors");
        }
        this.readiness = ((Application) attribute).getDatabaseReadiness();
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getServletPath();
        if (LIVE.equals(path)) {
            write(response, HttpServletResponse.SC_OK, "live");
        } else if (READY.equals(path)) {
            if (this.readiness.isReady()) {
                write(response, HttpServletResponse.SC_OK, "ready");
            } else {
                write(response, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "unavailable");
            }
        } else {
            // not mapped by web.xml
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    private static void write(HttpServletResponse response, int status, String text) throws IOException {
        response.setStatus(status);
        response.setHeader("Cache-Control", "no-store");
        response.setContentType(CONTENT_TYPE);
        response.getWriter().write(text + "\n");
    }
}
