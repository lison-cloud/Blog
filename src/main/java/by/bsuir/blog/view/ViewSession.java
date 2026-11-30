package by.bsuir.blog.view;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import by.bsuir.blog.security.SessionUser;

/**
 * What the views read of the session, without ever creating one. Every JSP is compiled with
 * {@code session="false"} ({@code fragment/sessionless.jspf}, a prelude in {@code web.xml}), so a
 * page shown to an anonymous reader opens no session and sends no cookie; {@code fragment/base.jspf}
 * sets the page variables {@code pageLang} and {@code account} from these functions, so the views
 * read them as before. A session is still created by what needs one: a language chosen
 * ({@code LocaleFilter}), the CSRF token of a POST form ({@code blog:csrfToken}), a log-in, a notice
 * or a log-in target.
 */
public final class ViewSession {

    /** The session attribute LocaleFilter keeps the language in ({@code en} or {@code ru}) */
    public static final String LANGUAGE_ATTRIBUTE = SessionUser.LANGUAGE_ATTRIBUTE;

    private ViewSession() {
    }

    /**
     * The reader's language: {@code ru} if the request's session chose it, else {@code en} (also
     * without a session). Views call it as {@code blog:language}.
     */
    public static String language(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && "ru".equals(session.getAttribute(LANGUAGE_ATTRIBUTE)) ? "ru" : "en";
    }

    /** The logged-in user of the request's session, or null; views call it as {@code blog:account} */
    public static SessionUser account(HttpServletRequest request) {
        return SessionUser.of(request).orElse(null);
    }

    /**
     * The address of the page being shown, as the browser asked for it (context path, path and
     * query), for the language links to come back to; null if the page was not asked for by GET (a
     * form's answer, which cannot be repeated) or is an error page. A page shown by a forward (every
     * view of the controller) is addressed by the request the forward came from. Views call it as
     * {@code blog:currentPage}; LocaleFilter follows it only if it is a safe target.
     */
    public static String currentPage(HttpServletRequest request) {
        if (!"GET".equals(request.getMethod()) || request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) != null) {
            return null;
        }
        Object forwardedUri = request.getAttribute(RequestDispatcher.FORWARD_REQUEST_URI);
        String uri;
        String query;
        if (forwardedUri != null) {
            uri = (String) forwardedUri;
            query = (String) request.getAttribute(RequestDispatcher.FORWARD_QUERY_STRING);
        } else {
            uri = request.getRequestURI();
            query = request.getQueryString();
        }
        return query == null ? uri : uri + "?" + query;
    }

}
