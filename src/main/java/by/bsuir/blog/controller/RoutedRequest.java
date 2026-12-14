package by.bsuir.blog.controller;

import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import by.bsuir.blog.routing.Route;
import by.bsuir.blog.routing.Routes;

/**
 * A request to a readable address as the controller sees it: its parameters are those of its
 * {@link Route} (the action and what the path carries) followed by the request's own (its query
 * string: the page number, the search text). A parameter of the route hides the request's parameter
 * of the same name, so {@code /post/a?action=deletePost&postSlug=b} is still the post {@code a}.
 * Everything else, the session and the request's address included, is the request's.
 */
final class RoutedRequest
        extends HttpServletRequestWrapper {

    private final Map<String, String[]> parameters;

    RoutedRequest(HttpServletRequest request, Route route) {
        super(request);
        Map<String, String[]> merged = new LinkedHashMap<>();
        merged.put(Routes.ACTION_PARAM, new String[] { route.getAction() });
        route.getParameters().forEach((name, value) -> merged.put(name, new String[] { value }));
        request.getParameterMap().forEach(merged::putIfAbsent);
        this.parameters = Collections.unmodifiableMap(merged);
    }

    @Override
    public String getParameter(String name) {
        String[] values = this.parameters.get(name);
        return values == null || values.length == 0 ? null : values[0];
    }

    @Override
    public Map<String, String[]> getParameterMap() {
        return this.parameters;
    }

    @Override
    public Enumeration<String> getParameterNames() {
        return Collections.enumeration(this.parameters.keySet());
    }

    @Override
    public String[] getParameterValues(String name) {
        String[] values = this.parameters.get(name);
        return values == null ? null : values.clone();
    }
}
