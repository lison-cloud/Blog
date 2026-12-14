package by.bsuir.blog.controller;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.Application;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.action.RegisteredAction;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.view.NavigationMenu;

public class Controller
    extends HttpServlet {

    private static final Logger LOGGER = LogManager.getLogger(Controller.class);

    private ActionFactory factory;
    /** Brings the session's account up to date before the access check; null in tests that need none */
    private AccountCheck accountCheck;
    /** Gives every request the navbar's categories; null in tests that need none */
    private NavigationMenu navigationMenu;

    public Controller() {
    }

    /** A controller over this factory, without a ServletContext and without account checks; for tests */
    Controller(ActionFactory factory) {
        this(factory, null, null);
    }

    /** A controller over this factory and account check, without a ServletContext; for tests */
    Controller(ActionFactory factory, AccountCheck accountCheck) {
        this(factory, accountCheck, null);
    }

    /** A controller over these, without a ServletContext; for tests */
    Controller(ActionFactory factory, AccountCheck accountCheck, NavigationMenu navigationMenu) {
        this.factory = factory;
        this.accountCheck = accountCheck;
        this.navigationMenu = navigationMenu;
    }

    /** The action factory; for tests */
    ActionFactory factory() {
        return this.factory;
    }

    /** Takes what PersistenceListener built and stored in the ServletContext */
    @Override
    public void init() throws ServletException {
        super.init();
        Object attribute = getServletContext().getAttribute(Application.CONTEXT_ATTRIBUTE);
        if (!(attribute instanceof Application)) {
            throw new ServletException("No application in the ServletContext attribute "
                    + Application.CONTEXT_ATTRIBUTE + ": PersistenceListener must be declared in web.xml"
                    + " and must have started without errors");
        }
        Application application = (Application) attribute;
        this.factory = application.getActionFactory();
        this.accountCheck = application.getAccountCheck();
        this.navigationMenu = application.getNavigationMenu();
    }

    /**
     * Answers an old address of a reading page with a permanent redirect to its readable one
     * ({@link #readableAddress}). Otherwise brings the session's account up to date ({@link AccountCheck}: a changed role or login is
     * copied, a changed password or a deleted account ends the session), then finds the action, checks
     * its access rule ({@link AccessControl}) against the updated session and only then runs it: an
     * unknown action is 404, a method it does not accept 405, a POST without the session's CSRF token
     * 403, an anonymous request to an action that
     * needs a user is sent to the log-in page (a GET comes back to the page afterwards), and a user
     * whose role does not allow the action gets 403. Before a page of an action that accepts POST is
     * shown, the session and its CSRF token exist (see {@link CsrfToken}).
     */
    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        Optional<String> readable = readableAddress(request);
        if (readable.isPresent()) {
            // an old address of a reading page, from a bookmark, a link or a search engine
            response.setStatus(HttpServletResponse.SC_MOVED_PERMANENTLY);
            response.setHeader("Location", request.getContextPath() + readable.get());
            return;
        }
        try {
            if (this.navigationMenu != null) {
                this.navigationMenu.addTo(request);
            }
            if (this.accountCheck != null) {
                this.accountCheck.check(request);
            }
            Optional<RegisteredAction> found = factory.getAction(request);
            if (!found.isPresent()) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            AccessRule rule = found.get().getRule();
            switch (AccessControl.check(rule, request)) {
            case WRONG_METHOD:
                response.setHeader("Allow", rule.allowHeader());
                response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
                return;
            case BAD_TOKEN:
                LOGGER.warn("Refused " + request.getMethod() + " action=" + request.getParameter("action")
                        + " without a valid CSRF token");
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            case LOG_IN:
                if (AccessRule.GET.equals(request.getMethod())) {
                    AccessControl.rememberTarget(request, target(request));
                }
                response.sendRedirect(request.getContextPath() + "/controller?action=login");
                return;
            case FORBIDDEN:
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            case ALLOW:
                break;
            }
            ActionResult result = found.get().getAction().execute(request, response);
            switch (result.getKind()) {
            case FORWARD:
                if (rule.allowsMethod(AccessRule.POST)) {
                    // the page shows a form that posts back to its action (log-in, sign-up, the
                    // delete confirmation), whose CSRF field needs a session: made now, before the
                    // page writes anything, because once more than the response buffer has been
                    // written the session cookie could no longer be sent
                    CsrfToken.of(request);
                }
                request.getRequestDispatcher(result.getPath()).forward(request, response);
                break;
            case REDIRECT:
                // a path inside the application: the context path is the request's, whatever it is
                response.sendRedirect(request.getContextPath() + result.getPath());
                break;
            case WRITTEN:
                break;
            }
        } catch (ActionException | UserServiceException | ServletException | IOException | RuntimeException e) {
            // the query string is left out of the log because it can hold a password
            LOGGER.error("Failed to handle " + request.getMethod() + " " + request.getRequestURI()
                    + " action=" + request.getParameter("action"), e);
            if (!response.isCommitted()) {
                // web.xml maps 500 to the error page; the client sees no stack trace
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
        }
    }

    /**
     * The readable address ({@link Routes#readable}) of a reading page asked for by GET at its old
     * {@code /controller?action=...} address, which is then answered with a permanent redirect to it;
     * empty for every other request: a request the router forwarded (already at its readable
     * address), a POST, a page without a readable address (a form, the settings, the admin area) or
     * one whose parameters cannot be written as one (a slug with a slash), which the action handles as
     * before
     */
    static Optional<String> readableAddress(HttpServletRequest request) {
        if (request.getDispatcherType() != DispatcherType.REQUEST || !AccessRule.GET.equals(request.getMethod())) {
            return Optional.empty();
        }
        return Routes.readable(request::getParameter);
    }

    /** The URL of this GET request, to come back to after logging in; it is on this server by construction */
    private static String target(HttpServletRequest request) {
        String query = request.getQueryString();
        return request.getRequestURI() + (query == null ? "" : "?" + query);
    }

    @Override
    public void destroy() {
        super.destroy();
    }
}
