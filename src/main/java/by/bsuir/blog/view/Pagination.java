package by.bsuir.blog.view;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;

import jakarta.servlet.http.HttpServletRequest;

import by.bsuir.blog.routing.Routes;

/**
 * The addresses of the "newer" and "older" links under a list of posts, and of the admin's list of
 * users (the EL function {@code blog:pageUrl}).
 */
public final class Pagination {

    /** The request parameter that holds the page number ({@code Action.PAGE_PARAM}) */
    static final String PAGE_PARAM = "page";

    private Pagination() {
    }

    /**
     * The address of page {@code page} of the list this request shows. A reading page's list has its
     * readable address ({@code Routes.readable}: {@code /blog/tag/Java?page=2}, with the search text
     * of a search and the language filter, {@code ?lang=ru&page=2}); any other list (the admin's) has the controller's, with every parameter of the
     * request except the page number, in their order and URL-encoded. Then {@code page}, which page 1
     * leaves out (its address is the list's own). The result is relative to the server, not
     * HTML-escaped: print it with {@code c:out}.
     */
    public static String url(HttpServletRequest request, int page) {
        String number = page > 1 ? String.valueOf(page) : null;
        Optional<String> readable = Routes
                .readable(name -> PAGE_PARAM.equals(name) ? number : request.getParameter(name));
        if (readable.isPresent()) {
            return request.getContextPath() + readable.get();
        }
        StringJoiner query = new StringJoiner("&");
        for (Map.Entry<String, String[]> parameter : request.getParameterMap().entrySet()) {
            if (PAGE_PARAM.equals(parameter.getKey())) {
                continue;
            }
            for (String value : parameter.getValue()) {
                query.add(encode(parameter.getKey()) + "=" + encode(value));
            }
        }
        if (page > 1) {
            query.add(PAGE_PARAM + "=" + page);
        }
        String path = request.getContextPath() + Routes.CONTROLLER;
        return query.length() == 0 ? path : path + "?" + query;
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 is always supported", e);
        }
    }
}
