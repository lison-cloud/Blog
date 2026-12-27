package by.bsuir.blog.action.impl;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.view.SiteUrl;

/**
 * {@code /robots.txt}: crawlers may read the reading pages, which have readable addresses, but not the
 * controller's addresses (the forms, the editor, the settings, the admin area, and the old addresses
 * of the reading pages, which redirect), the search results or the health checks; the sitemap is named by its absolute
 * address, built from the request ({@link SiteUrl}). Plain text in UTF-8, no session.
 * <p>
 * Crawlers read {@code robots.txt} only at the root of a host. Deployed at the root context the
 * application serves it there; under a context path ({@code /blog}) the file must be copied or
 * proxied to the host's root, and its paths already carry the context path.
 */
public class RobotsAction
        implements Action {

    static final String CONTENT_TYPE = "text/plain; charset=UTF-8";

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        response.setContentType(CONTENT_TYPE);
        try {
            response.getWriter().write(text(request.getContextPath(), SiteUrl.base(request)));
        } catch (IOException e) {
            throw new ActionException("Can't write robots.txt", e);
        }
        return ActionResult.written();
    }

    /** The file for an application under this context path at this absolute address */
    static String text(String contextPath, String base) {
        return "User-agent: *\n"
                + "Allow: " + contextPath + Routes.HOME + "\n"
                + "Disallow: " + contextPath + Routes.CONTROLLER + "\n"
                + "Disallow: " + contextPath + Routes.SEARCH + "\n"
                + "Disallow: " + contextPath + Routes.HEALTH + "\n"
                + "\n"
                + "Sitemap: " + base + Routes.SITEMAP + "\n";
    }
}
