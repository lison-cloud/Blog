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
import jakarta.servlet.http.HttpSession;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Keeps the reader's language: the session attribute {@code lang} ({@code en} or {@code ru}), which
 * {@code fragment/base.jspf} reads and which is {@code en} when absent. A {@code language} request
 * parameter switches it and redirects back to the last page shown by GET (the session attribute
 * {@code latest}), or home if there is none.
 * <p>
 * The filter creates a session only when it has something to store: a language the reader chose. It
 * never opens one for a plain request (an RSS reader, a crawler), and it remembers the latest page
 * only in a session that exists after the page was handled (pages open one for the CSRF token of
 * their forms and for the logged-in user).
 */
public class LocaleFilter implements Filter {

    private static final Logger LOGGER = LogManager.getLogger(LocaleFilter.class);

    /** The session attribute that holds the reader's language */
    static final String LANGUAGE = "lang";

    /** The session attribute that holds the address of the last page shown by GET */
    static final String LATEST = "latest";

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
            String latest = (String) session.getAttribute(LATEST);
            // no page seen yet: the home page, not this URL, which would switch the language again
            // and redirect to itself forever
            response.sendRedirect(latest != null ? latest : request.getContextPath() + "/controller");
            return;
        }

        chain.doFilter(req, resp);

        // only a GET can be repeated: switching the language after a form was sent (a POST, e.g. a
        // failed log-in) goes back to the last page that was shown by GET; the RSS feed is no page
        // to come back to
        if ("GET".equals(request.getMethod()) && !"rss".equalsIgnoreCase(request.getParameter("action"))) {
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

    @Override
    public void destroy() {}

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {}

}