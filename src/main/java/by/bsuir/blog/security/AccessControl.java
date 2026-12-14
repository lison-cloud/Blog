package by.bsuir.blog.security;

import java.util.Optional;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import by.bsuir.blog.routing.Routes;

/**
 * The central check the controller makes before it runs an action: it compares the request with the
 * action's {@link AccessRule}. The order matters: a wrong method is refused before anything else, a
 * POST without the CSRF token before the user is looked at, and an anonymous user is sent to log in
 * before their role is looked at.
 */
public final class AccessControl {

    /**
     * The session attribute that holds the URL of the page an anonymous user asked for before being
     * sent to log in; {@code LoginAction} redirects there afterwards
     */
    public static final String TARGET_ATTRIBUTE = "target";

    /**
     * A target to come back to, as a path inside the application: the controller, with an optional
     * query string of URL-safe and percent-encoded characters only, or a readable address
     * ({@link Routes#isReadableAddress}, which is as strict). No scheme, host, {@code //}, backslash,
     * space or line break can get through, so a target cannot send the browser to another site, or
     * put anything into the {@code Location} header but an address of this application.
     */
    private static final Pattern SAFE_TARGET = Pattern.compile("/controller(\\?[A-Za-z0-9._~%&=+-]*)?");

    /** What the controller does with a request */
    public enum Verdict {
        /** Run the action */
        ALLOW,
        /** 405: the action does not accept this HTTP method */
        WRONG_METHOD,
        /** 403: a POST without the session's CSRF token ({@link CsrfToken}) */
        BAD_TOKEN,
        /** Redirect to the log-in page: the action needs a logged-in user and there is none */
        LOG_IN,
        /** 403: the user is logged in, but their role does not allow the action */
        FORBIDDEN
    }

    private AccessControl() {
    }

    /**
     * The target as a path inside the application, if it is a safe address to come back to after
     * logging in: the request's context path followed by a path that {@link #SAFE_TARGET} accepts,
     * as a browser addresses the page ({@code /blog/post/a} under the context path {@code /blog} gives
     * {@code /post/a}, and {@code /blog/controller?action=settings} gives
     * {@code /controller?action=settings})
     */
    public static Optional<String> safeTarget(HttpServletRequest request, String target) {
        String contextPath = request.getContextPath();
        if (target == null || !target.startsWith(contextPath)) {
            return Optional.empty();
        }
        return insideApp(target.substring(contextPath.length()));
    }

    /**
     * The path inside the application if {@link #SAFE_TARGET} accepts it or it is a readable address of
     * a page ({@code /post/a}, {@code /tag/C%2B%2B?page=2}, {@code /}); a readable path that stands
     * for no page, such as {@code /css/main.css} or {@code /post/a/b}, is refused
     */
    private static Optional<String> insideApp(String path) {
        return path != null && (SAFE_TARGET.matcher(path).matches() || Routes.isReadableAddress(path))
                ? Optional.of(path)
                : Optional.empty();
    }

    /**
     * Remembers in the session where to go after logging in, as a path inside the application, if
     * the target is safe ({@link #safeTarget}); an unsafe one is ignored. The controller remembers the
     * page of a GET it sent to log in; {@code LoginAction} remembers the page that the log-in link
     * names, such as the post whose "log in to comment" link was followed.
     */
    public static void rememberTarget(HttpServletRequest request, String target) {
        safeTarget(request, target).ifPresent(safe -> request.getSession().setAttribute(TARGET_ATTRIBUTE, safe));
    }

    /**
     * The remembered target, a path inside the application, removed from the session; empty if none
     * is remembered or the one remembered is not safe. Called after a successful log-in or sign-up.
     */
    public static Optional<String> takeTarget(HttpSession session) {
        Object target = session.getAttribute(TARGET_ATTRIBUTE);
        session.removeAttribute(TARGET_ATTRIBUTE);
        return insideApp(target instanceof String ? (String) target : null);
    }

    public static Verdict check(AccessRule rule, HttpServletRequest request) {
        if (!rule.allowsMethod(request.getMethod())) {
            return Verdict.WRONG_METHOD;
        }
        // every POST, whoever sends it: log-in and sign-up forms carry the token too
        if (AccessRule.POST.equals(request.getMethod()) && !CsrfToken.matches(request)) {
            return Verdict.BAD_TOKEN;
        }
        SessionUser user = SessionUser.of(request).orElse(null);
        if (rule.getAccess().allows(user)) {
            return Verdict.ALLOW;
        }
        return user == null ? Verdict.LOG_IN : Verdict.FORBIDDEN;
    }

}
