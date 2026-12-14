package by.bsuir.blog.filter;

import java.io.IOException;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.routing.Route;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.security.AccessControl;

/**
 * Keeps the reader's language: the session attribute {@code lang} ({@code en} or {@code ru}), which
 * the views read through {@code ViewSession.language} and which is {@code en} when absent. A
 * {@code language} request parameter switches it and redirects back to the page the link names in
 * {@code target} if that is a safe address ({@code AccessControl.safeTarget}), else to the last page
 * shown by GET (the session attribute {@code latest}), else home.
 * <p>
 * The filter creates a session only when it has something to store: a language the reader chose. It
 * never opens one for a plain request (an anonymous reader, an RSS reader, a crawler), and it
 * remembers the latest page only in a session that exists after the page was handled (a logged-in
 * user's, or one opened for the CSRF token of a form or for a language).
 */
public class LocaleFilter implements Filter {

    private static final Logger LOGGER = LogManager.getLogger(LocaleFilter.class);

    /** The session attribute that holds the reader's language */
    static final String LANGUAGE = "lang";

    /** The session attribute that holds the address of the last page shown by GET */
    public static final String LATEST = "latest";

    /** The parameter of a language link that names the page it is on ({@code ViewSession.currentPage}) */
    static final String TARGET = "target";

    /** The actions that answer with a document rather than a page */
    private static final Set<String> DOCUMENTS = new HashSet<>(Arrays.asList("rss", "sitemap", "robots"));

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;
        response.setHeader("Cache-Control", "private, no-store, no-cache, must-revalidate");

        String locale = req.getParameter("language");
        if (locale != null) {
            // a choice to remember: the one case in which this filter creates a session
            HttpSession session = request.getSession();
            // only the languages there are bundles for; <html lang> is printed from this value
            if ("en".equals(locale) || "ru".equals(locale)) {
                session.setAttribute(LANGUAGE, locale);
            }
            // back to the page the link was on (it names itself in target, as a reader without a session
            // has no latest page), else to the latest one; never this URL, which would switch the
            // language again and redirect to itself forever, so the home page if there is neither
            Optional<String> target = AccessControl.safeTarget(request, request.getParameter(TARGET));
            String latest = (String) session.getAttribute(LATEST);
            if (target.isPresent()) {
                response.sendRedirect(request.getContextPath() + target.get());
            } else {
                response.sendRedirect(latest != null ? latest : request.getContextPath() + Routes.HOME);
            }
            return;
        }

        chain.doFilter(req, resp);

        // only a GET can be repeated: switching the language after a form was sent (a POST, e.g. a
        // failed log-in) goes back to the last page that was shown by GET; the RSS feed, the sitemap
        // and robots.txt are no pages to come back to, and a redirect (an old address) shows none
        if ("GET".equals(request.getMethod()) && !isDocument(request) && response.getStatus() / 100 != 3) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                StringBuilder builder = new StringBuilder(request.getRequestURL());
                String query = request.getQueryString();
                if (query != null) {
                    builder.append("?").append(query);
                }
                session.setAttribute(LATEST, builder.toString());
                // without the query string, which can hold a password
                LOGGER.debug("Latest page: {}", request.getRequestURL());
            }
        }
    }

    /**
     * Whether the request asks for a document that is not a page: the RSS feed, the sitemap or
     * robots.txt, by their readable address ({@code /feed.xml}) or the controller's
     * ({@code action=rss})
     */
    static boolean isDocument(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();
        String action = Routes.resolve(request.getServletPath() + (pathInfo == null ? "" : pathInfo))
                .map(Route::getAction).orElse(request.getParameter("action"));
        return action != null && DOCUMENTS.contains(action.toLowerCase(Locale.ROOT));
    }

    @Override
    public void destroy() {}

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {}

}