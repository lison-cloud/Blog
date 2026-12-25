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

import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.security.AccessControl;

/**
 * Keeps the reader's language: the session attribute {@code lang} ({@code en} or {@code ru}), which
 * the views read through {@code ViewSession.language} and which is {@code en} when absent. A
 * {@code language} request parameter switches it and redirects back to the page the link names in
 * {@code target} if that is a safe address ({@code AccessControl.safeTarget}), else to the home page.
 * <p>
 * The filter creates a session only when it has something to store: a language the reader chose. It
 * never opens one for a plain request (an anonymous reader, an RSS reader, a crawler), and it writes
 * nothing to the session of a plain page view, which would cost the session store an UPDATE.
 * (Until phase B of the cloud plan it remembered the last page shown by GET in the session attribute
 * {@code latest} as the fallback; every language link names its page, so it was dropped.)
 */
public class LocaleFilter implements Filter {

    /** The session attribute that holds the reader's language */
    static final String LANGUAGE = "lang";

    /** The parameter of a language link that names the page it is on ({@code ViewSession.currentPage}) */
    static final String TARGET = "target";

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;
        response.setHeader("Cache-Control", "private, no-store, no-cache, must-revalidate");

        String locale = req.getParameter("language");
        if (locale == null) {
            chain.doFilter(req, resp);
            return;
        }
        // a choice to remember: the one case in which this filter creates a session
        HttpSession session = request.getSession();
        // only the languages there are bundles for; <html lang> is printed from this value
        if ("en".equals(locale) || "ru".equals(locale)) {
            session.setAttribute(LANGUAGE, locale);
        }
        // back to the page the link was on, else home; never this URL, which would switch the language
        // again and redirect to itself forever. The address is a path inside the application, so the
        // redirect keeps the scheme and host the browser used (relative to the request, as behind a
        // proxy that terminates TLS)
        String target = AccessControl.safeTarget(request, request.getParameter(TARGET)).orElse(Routes.HOME);
        response.sendRedirect(request.getContextPath() + target);
    }

    @Override
    public void destroy() {}

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {}

}