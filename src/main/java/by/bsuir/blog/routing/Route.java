package by.bsuir.blog.routing;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * What a readable address stands for: the action that shows the page and the request parameters
 * its path carries ({@code /post/hello} is {@code postDetail} with {@code postSlug=hello}). The
 * query string of the address (the page number, the search text) is not part of it: the router
 * passes it on as it came. Immutable; two routes are equal when they name the same action with the
 * same parameters.
 */
public final class Route {

    private final String action;
    private final Map<String, String> parameters;

    Route(String action, Map<String, String> parameters) {
        this.action = Objects.requireNonNull(action);
        this.parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }

    /** The action's name as the views spell it ({@code postDetail}); the factory ignores its case */
    public String getAction() {
        return this.action;
    }

    /** The parameters the path carries, decoded, in the order of the path */
    public Map<String, String> getParameters() {
        return this.parameters;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Route)) {
            return false;
        }
        Route other = (Route) o;
        return this.action.equals(other.action) && this.parameters.equals(other.parameters);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.action, this.parameters);
    }

    @Override
    public String toString() {
        return this.action + " " + this.parameters;
    }
}
