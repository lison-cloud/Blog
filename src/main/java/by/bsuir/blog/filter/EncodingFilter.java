package by.bsuir.blog.filter;

import java.io.IOException;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;

/**
 * Decodes request parameters and encodes responses as UTF-8.
 * <p>
 * Browsers send form data as UTF-8 without naming a charset, and Tomcat 9 then decodes POST bodies
 * as ISO-8859-1, which garbles Cyrillic. The encoding can no longer be changed once any parameter
 * has been read, so this filter must run before every other filter (see web.xml).
 */
public class EncodingFilter
        implements Filter {

    private static final String ENCODING = "UTF-8";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        // a charset the client did name is kept
        if (request.getCharacterEncoding() == null) {
            request.setCharacterEncoding(ENCODING);
        }
        response.setCharacterEncoding(ENCODING);
        chain.doFilter(request, response);
    }

    @Override
    public void destroy() {
    }

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
    }

}
