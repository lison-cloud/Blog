package by.bsuir.blog.security;

import javax.servlet.http.HttpServletRequest;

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
