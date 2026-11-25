package by.bsuir.blog.action.impl;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import by.bsuir.blog.action.Action;

/**
 * Logs out: the session is invalidated, so nothing of the account, the CSRF token or a remembered
 * target survives. The chosen language is not about the account, so the new session keeps it.
 */
public class LogoutAction
        implements Action {

    /** The session attribute LocaleFilter keeps the language in */
    static final String LANGUAGE_ATTRIBUTE = "lang";

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object language = session.getAttribute(LANGUAGE_ATTRIBUTE);
            session.invalidate();
            if (language != null) {
                request.getSession().setAttribute(LANGUAGE_ATTRIBUTE, language);
            }
        }
        return "/blog";
    }
}
