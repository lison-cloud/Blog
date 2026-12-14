package by.bsuir.blog.view;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * A one-time message about what the last action did ("Saved.", "The category is in use."), shown
 * once at the top of the page the action redirected to (post/redirect/get). It is kept in the session
 * between the redirect and the next page, which {@link #take}s it; the view prints it with
 * {@code fragment/notice.jspf}. The message is a bundle key; its arguments (a login, a title) are
 * user text, which the fragment escapes. Never put a password in a notice: the session can be
 * written to disk.
 */
public final class Notice
        implements Serializable {

    private static final long serialVersionUID = 1L;

    /** The session attribute that holds the notice until it is shown, and the request attribute that shows it */
    public static final String ATTRIBUTE = "notice";

    private final String key;
    private final List<String> args;
    private final boolean failure;

    private Notice(String key, boolean failure, String... args) {
        this.key = key;
        this.failure = failure;
        this.args = Collections.unmodifiableList(Arrays.asList(args));
    }

    /** A notice that something was done */
    public static Notice success(String key, String... args) {
        return new Notice(key, false, args);
    }

    /** A notice that something was refused or failed */
    public static Notice failure(String key, String... args) {
        return new Notice(key, true, args);
    }

    /** Keeps the notice in the session for the next page */
    public static void flash(HttpServletRequest request, Notice notice) {
        request.getSession().setAttribute(ATTRIBUTE, notice);
    }

    /** Moves the session's notice, if any, to the request, where the page shows it; it is shown once */
    public static void take(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        Object notice = session.getAttribute(ATTRIBUTE);
        if (notice instanceof Notice) {
            session.removeAttribute(ATTRIBUTE);
            request.setAttribute(ATTRIBUTE, notice);
        }
    }

    public String getKey() {
        return key;
    }

    public List<String> getArgs() {
        return args;
    }

    public boolean isFailure() {
        return failure;
    }
}
