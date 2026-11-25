package by.bsuir.blog.filter;

import java.io.IOException;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class LocaleFilter implements Filter {

    private static final Logger LOGGER = LogManager.getLogger(LocaleFilter.class);

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;
        response.setHeader("Cache-Control", "private, no-store, no-cache, must-revalidate");

        HttpSession session = request.getSession();


        if(session.getAttribute("lang") == null) {
            session.setAttribute("lang", "en");
        }

        String locale = req.getParameter("language");

        if (locale == null) {
            // only a GET can be repeated: switching the language after a form was sent (a POST,
            // e.g. a failed log-in) goes back to the last page that was shown by GET
            // the RSS feed is no page to come back to
            if ("GET".equals(request.getMethod()) && !"rss".equalsIgnoreCase(request.getParameter("action"))) {
                StringBuilder builder = new StringBuilder(request.getRequestURL());
                String query = request.getQueryString();
                if (query != null) {
                    builder.append("?").append(query);
                }
                session.setAttribute("latest", builder.toString());
                // without the query string, which can hold a password
                LOGGER.debug("Latest page: {}", request.getRequestURL());
            }
        } else {
            // only the languages there are bundles for; <html lang> is printed from this value
            if ("en".equals(locale) || "ru".equals(locale)) {
                session.setAttribute("lang", locale);
            }
            String latest = (String) session.getAttribute("latest");
            // no page seen yet: the home page, not this URL, which would switch the language again
            // and redirect to itself forever
            response.sendRedirect(latest != null ? latest : request.getContextPath() + "/controller");
            return;
        }

        chain.doFilter(req, resp);
    }

    @Override
    public void destroy() {}

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {}

}