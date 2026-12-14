package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.security.SessionUser;

/**
 * Logs out ({@link SessionUser#logOut}): the session is invalidated, so nothing of the account, the
 * CSRF token or a remembered target survives. The chosen language is not about the account, so the
 * new session keeps it.
 */
public class LogoutAction
        implements Action {

    /** The session attribute LocaleFilter keeps the language in */
    static final String LANGUAGE_ATTRIBUTE = SessionUser.LANGUAGE_ATTRIBUTE;

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) {
        SessionUser.logOut(request);
        return ActionResult.home();
    }
}
