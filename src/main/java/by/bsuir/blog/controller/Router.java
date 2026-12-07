package by.bsuir.blog.controller;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.Application;
import by.bsuir.blog.routing.Route;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.view.NavigationMenu;

/**
 * The servlet of the readable addresses ({@code /post/<slug>}, {@code /tag/<title>}, the home page
 * {@code /} and the others of {@link Routes}; {@code web.xml} maps it to
 * {@link Routes#URL_PATTERNS}). It finds the page the path stands for and forwards the request to the
 * controller with that page's action and parameters ({@link RoutedRequest}), so the controller
 * handles it exactly as the same page asked for by its {@code /controller?action=...} address: the
 * account check, the access rule, the CSRF check of a POST, the action and its view. The address the
 * browser used stays the request's ({@code ViewSession.currentPage}, the canonical link, the
 * language switch's target). A path that stands for no page is 404.
 */
public class Router
        extends HttpServlet {

    /** Gives the 404 page the navbar's categories; null in tests that need none */
    private NavigationMenu navigationMenu;

    public Router() {
    }

    /** A router without a ServletContext; for tests */
    Router(NavigationMenu navigationMenu) {
        this.navigationMenu = navigationMenu;
    }

    /** Takes the navigation menu from what PersistenceListener stored in the ServletContext */
    @Override
    public void init() throws ServletException {
        super.init();
        Object attribute = getServletContext().getAttribute(Application.CONTEXT_ATTRIBUTE);
        if (!(attribute instanceof Application)) {
            throw new ServletException("No application in the ServletContext attribute "
                    + Application.CONTEXT_ATTRIBUTE + ": PersistenceListener must be declared in web.xml"
                    + " and must have started without errors");
        }
        this.navigationMenu = ((Application) attribute).getNavigationMenu();
    }

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        Optional<Route> route = Routes.resolve(path(request));
        if (!route.isPresent()) {
            if (this.navigationMenu != null) {
                this.navigationMenu.addTo(request);
            }
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        request.getRequestDispatcher(Routes.CONTROLLER).forward(new RoutedRequest(request, route.get()), response);
    }

    /**
     * The decoded path inside the application: the servlet path and the path info ({@code /tag} and
     * {@code /C++}); the context root is the servlet path "" with the path info "/"
     */
    static String path(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();
        return request.getServletPath() + (pathInfo == null ? "" : pathInfo);
    }
}
