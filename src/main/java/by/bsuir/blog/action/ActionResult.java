package by.bsuir.blog.action;

import java.util.Objects;

import by.bsuir.blog.routing.Routes;

/**
 * What the controller does after an action has run: forward to a view, redirect the browser to a
 * page of this application, or nothing, because the action has written the whole response itself.
 * <p>
 * A redirect names a path inside the application ({@code /post/hello}, built by {@code Routes}, or
 * {@code /controller?action=settings}); the
 * controller puts the request's context path in front of it, so the application works under any
 * context path. Immutable; two results are equal when they do the same thing.
 */
public final class ActionResult {

    /** The three things the controller can do */
    public enum Kind {
        /** Forward the request to a view, a JSP under {@code /WEB-INF/pages/} */
        FORWARD,
        /** Send a redirect to a page of this application (post/redirect/get) */
        REDIRECT,
        /** Nothing: the action has written the response (the RSS feed) */
        WRITTEN
    }

    /** The home page, the feed: the context root ({@code Routes.HOME}) */
    public static final String HOME = Routes.HOME;

    private static final ActionResult WRITTEN = new ActionResult(Kind.WRITTEN, null);

    private final Kind kind;
    /** The view's path, or the redirect's path inside the application; null when written */
    private final String path;

    private ActionResult(Kind kind, String path) {
        this.kind = kind;
        this.path = path;
    }

    /** Forward to this view, a path inside the application such as {@code /WEB-INF/pages/main.jsp} */
    public static ActionResult forward(String view) {
        return new ActionResult(Kind.FORWARD, requirePath(view));
    }

    /**
     * Redirect to this page of the application, a path that starts with {@code /} and does not
     * include the context path, such as {@code /controller?action=settings}
     */
    public static ActionResult redirect(String pathInsideApp) {
        return new ActionResult(Kind.REDIRECT, requirePath(pathInsideApp));
    }

    /** Redirect to the home page ({@link #HOME}) */
    public static ActionResult home() {
        return redirect(HOME);
    }

    /** The action has written the whole response; the controller neither forwards nor redirects */
    public static ActionResult written() {
        return WRITTEN;
    }

    private static String requirePath(String path) {
        if (path == null || !path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalArgumentException("not a path inside the application: " + path);
        }
        return path;
    }

    public Kind getKind() {
        return this.kind;
    }

    /** The view to forward to, or the path inside the application to redirect to; null when written */
    public String getPath() {
        return this.path;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ActionResult)) {
            return false;
        }
        ActionResult other = (ActionResult) o;
        return this.kind == other.kind && Objects.equals(this.path, other.path);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.kind, this.path);
    }

    @Override
    public String toString() {
        return this.path == null ? this.kind.toString() : this.kind + " " + this.path;
    }
}
