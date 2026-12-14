package by.bsuir.blog.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * The per-session token against cross-site request forgery. Every POST form carries it in the
 * hidden field {@link #PARAMETER} ({@code fragment/csrfField.jspf}), and the controller refuses a
 * POST whose field does not match the session's token with 403 ({@link AccessControl}). Another
 * site can make a browser send a POST with the user's cookie, but it cannot read the token, so it
 * cannot fill in the field.
 * <p>
 * The token is 32 random bytes from {@link SecureRandom}, made when a page first needs it and
 * replaced at log-in and sign-up together with the session id ({@link SessionUser#logIn}).
 */
public final class CsrfToken {

    /** The name of the hidden form field */
    public static final String PARAMETER = "csrf";

    /** The session attribute that holds the token */
    public static final String ATTRIBUTE = "csrf";

    private static final int BYTES = 32;

    /** Thread-safe; seeded by the platform (on Linux from /dev/urandom, which does not block) */
    private static final SecureRandom RANDOM = new SecureRandom();

    private CsrfToken() {
    }

    /**
     * The token of the request's session, which is created if there is none (a page with a POST form
     * needs one); makes a token if the session has none yet. Views call it as blog:csrfToken, so only
     * a page that shows a POST form opens a session for it.
     * <p>
     * A session made while a page renders would fail once the page had written more than the
     * response buffer (its cookie could no longer be sent), so the controller calls this before it
     * forwards to the page of an action that accepts POST (log-in, sign-up); every other page with a
     * POST form is shown only to a logged-in user, whose session exists.
     */
    public static String of(HttpServletRequest request) {
        return of(request.getSession());
    }

    /** The session's token; makes one if the session has none yet */
    public static String of(HttpSession session) {
        synchronized (session) {
            Object token = session.getAttribute(ATTRIBUTE);
            if (token instanceof String) {
                return (String) token;
            }
            return rotate(session);
        }
    }

    /** Gives the session a new token, so that one read before is worth nothing; returns it */
    public static String rotate(HttpSession session) {
        byte[] bytes = new byte[BYTES];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        session.setAttribute(ATTRIBUTE, token);
        return token;
    }

    /**
     * True if the request's {@link #PARAMETER} equals its session's token. False if the request has
     * no session, the session no token, or the request no field.
     */
    public static boolean matches(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        Object expected = session.getAttribute(ATTRIBUTE);
        String presented = request.getParameter(PARAMETER);
        return expected instanceof String && presented != null && equalInConstantTime((String) expected, presented);
    }

    /**
     * Compares without stopping at the first difference ({@link MessageDigest#isEqual} looks at
     * every byte), so the time a refusal takes does not tell an attacker how much of a guess was
     * right
     */
    static boolean equalInConstantTime(String expected, String presented) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                presented.getBytes(StandardCharsets.UTF_8));
    }

}
