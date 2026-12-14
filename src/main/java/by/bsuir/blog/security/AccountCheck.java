package by.bsuir.blog.security;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.dto.Account;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;

/**
 * Keeps the session's {@link SessionUser} in step with the database. The controller calls
 * {@link #check} at the start of every request, before the access rule is applied, so what an admin
 * changes takes effect on the user's next request, not at their next log-in:
 * <ul>
 * <li>a changed role or login replaces the session's copy (a promoted user can open the editor at
 * once, a demoted one gets 403);</li>
 * <li>a changed password (reset by an admin, or changed by the user in another session) or a deleted
 * account ends the session, as logging out does, and the request goes on as anonymous.</li>
 * </ul>
 * It reads the account by primary key, one indexed query per request of a logged-in user, and keeps
 * nothing in memory, so it is equally correct with one Tomcat instance or several behind a load
 * balancer, and after a restart.
 */
public final class AccountCheck {

    private static final Logger LOGGER = LogManager.getLogger(AccountCheck.class);

    private final UserService userService;

    public AccountCheck(UserService userService) {
        this.userService = userService;
    }

    /**
     * Compares the logged-in user of the request's session, if any, with their account, and updates
     * or ends the session as described above. Does nothing for an anonymous request.
     *
     * @throws UserServiceException
     *             if the account cannot be read; the session is left as it was
     */
    public void check(HttpServletRequest request) throws UserServiceException {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        Object attribute = session.getAttribute(SessionUser.ATTRIBUTE);
        if (!(attribute instanceof SessionUser)) {
            return;
        }
        SessionUser user = (SessionUser) attribute;
        Optional<Account> account = this.userService.getAccount(user.getId());
        if (!account.isPresent() || !account.get().getPasswordStamp().equals(user.getPasswordStamp())) {
            // the id only: a login or email would identify a person
            LOGGER.info("Ended a session of user id {}: the account was deleted or its password changed",
                    user.getId());
            SessionUser.logOut(request);
            return;
        }
        SessionUser current = SessionUser.of(account.get());
        if (!current.equals(user)) {
            session.setAttribute(SessionUser.ATTRIBUTE, current);
        }
    }
}
