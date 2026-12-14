package by.bsuir.blog.view;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryServiceException;

/**
 * What the navbar lists besides fixed links: the categories from the database, which the controller
 * puts into every request as {@link #CATEGORIES} before the action runs, so that every page (also the
 * 403, 404 and 500 pages of a request the controller handled) has them. The category service caches
 * them, so this costs no query while no category changes.
 */
public final class NavigationMenu {

    private static final Logger LOGGER = LogManager.getLogger(NavigationMenu.class);

    /** The request attribute with the categories (a list of {@code dto.Category}) that the navbar lists */
    public static final String CATEGORIES = "navCategories";

    private final CategoryService categoryService;

    public NavigationMenu(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /**
     * Sets {@link #CATEGORIES}. If they cannot be read, the navbar goes without them and the request
     * goes on: the page it ends on (often the error page, when the database is down) still renders.
     */
    public void addTo(HttpServletRequest request) {
        try {
            request.setAttribute(CATEGORIES, this.categoryService.getAll());
        } catch (CategoryServiceException e) {
            LOGGER.warn("The navbar goes without categories: they could not be read", e);
        }
    }
}
