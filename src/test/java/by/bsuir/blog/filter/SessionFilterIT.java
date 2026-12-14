package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletRequest;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.SessionRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.repository.impl.UserInfoRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRoleRepositoryImpl;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.impl.MovingClock;
import by.bsuir.blog.service.impl.SessionServiceImpl;
import by.bsuir.blog.service.impl.UserServiceImpl;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;
import by.bsuir.blog.view.Notice;
import by.bsuir.blog.view.ViewSession;

/**
 * Sessions through {@link SessionFilter} on MySQL, as two Tomcat instances see them: each "instance"
 * has its own pool, store and filter on the one database. Also the statements a request costs.
 */
class SessionFilterIT {

    private static final String COUNT = "SELECT COUNT(*) FROM blog.http_session";

    private final MovingClock clock = new MovingClock(Instant.now());
    private IntegrationDatabase db;
    private IntegrationDatabase otherDb;
    private SessionFilter first;
    private SessionFilter second;
    private AccountCheck accountCheck;
    private Account writer;
    private final SessionFilterTest.Browser browser = new SessionFilterTest.Browser();

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.otherDb = this.db.another();
        this.first = filter(this.db);
        this.second = filter(this.otherDb);
        UserService users = users(this.db);
        this.accountCheck = new AccountCheck(users);
        this.writer = users.getAccount(2).get();
        this.db.statements();
    }

    @AfterEach
    void tearDown() throws Exception {
        this.otherDb.close();
        this.db.close();
    }

    private SessionFilter filter(IntegrationDatabase database) {
        return new SessionFilter(new SessionServiceImpl(
                new SessionRepositoryImpl(database.entityManager(), database.metadata()), this.clock,
                new SecureRandom(), Duration.ofMinutes(30)));
    }

    private static UserService users(IntegrationDatabase database) {
        return new UserServiceImpl(new UserRepositoryImpl(database.entityManager(), database.metadata()),
                new UserRoleRepositoryImpl(database.entityManager(), database.metadata()),
                new UserInfoRepositoryImpl(database.entityManager(), database.metadata()),
                new PostRepositoryImpl(database.entityManager(), database.metadata()),
                new PostCommentRepositoryImpl(database.entityManager(), database.metadata()),
                new AuthenticationUtilImpl(), new TransactionsImpl(database.entityManagerFactory().transactionManager()));
    }

    /** Logs the browser in as writer on the first instance */
    private void logIn() throws Exception {
        this.browser.get(this.first, (request, response) -> CsrfToken.of(request));
        this.browser.send(this.first, FakeHttpServletRequest.post(), (request, response) -> {
            SessionUser.logIn(request, this.writer);
            response.sendRedirect("/blog/");
        });
        assertNotNull(this.browser.cookie);
        this.db.statements();
        this.otherDb.statements();
    }

    @Test
    void testAnAnonymousRequestCostsNoStatementAndGetsNoCookie() throws Exception {
        assertTrue(this.browser.get(this.first, (request, response) -> {
            this.accountCheck.check(request);
            assertEquals("en", ViewSession.language(request));
            assertNull(ViewSession.account(request));
            response.getWriter().write("<html>");
        }).cookies().isEmpty());

        assertEquals(0, this.db.statements());
        assertEquals(0, this.db.count(COUNT));
    }

    @Test
    void testALoggedInPageCostsOneStatementForTheSessionAndOneForTheAccount() throws Exception {
        logIn();

        this.browser.get(this.first, (request, response) -> {
            this.accountCheck.check(request);
            assertEquals("writer", ViewSession.account(request).getLogin());
            CsrfToken.of(request);
            response.getWriter().write("<html>");
        });

        assertEquals(2, this.db.statements());
    }

    /** Pages viewed one after another change nothing in the session, so none of them writes it */
    @Test
    void testALoggedInReaderGoingFromPageToPageCausesNoSessionWrite() throws Exception {
        logIn();

        for (String path : new String[] { "/tags", "/about", "/" }) {
            this.browser.send(this.first, FakeHttpServletRequest.get().path(path, null),
                    (request, response) -> new LocaleFilter().doFilter(request, response, (req, resp) -> {
                        try {
                            this.accountCheck.check((HttpServletRequest) req);
                        } catch (UserServiceException e) {
                            throw new AssertionError(e);
                        }
                        CsrfToken.of((HttpServletRequest) req);
                        resp.getWriter().write("<html>");
                    }));

            assertEquals(2, this.db.statements(), path + ": the session's SELECT and the account's, no UPDATE");
        }
    }

    @Test
    void testTwoInstancesShareTheSessionFromLogInToLogOut() throws Exception {
        logIn();
        String token = this.browser.cookie;

        // the second instance knows the member and the CSRF token of a form the first one showed
        String[] csrf = new String[1];
        this.browser.get(this.first, (request, response) -> csrf[0] = CsrfToken.of(request));
        this.browser.send(this.second, FakeHttpServletRequest.post().param(CsrfToken.PARAMETER, csrf[0]),
                (request, response) -> {
                    assertTrue(CsrfToken.matches(request));
                    assertEquals("writer", SessionUser.current(request).getLogin());
                    Notice.flash(request, Notice.success("blog.comment.sent"));
                    request.getSession().setAttribute(SessionUser.LANGUAGE_ATTRIBUTE, "ru");
                    response.sendRedirect("/blog/post/a");
                });
        this.browser.get(this.first, (request, response) -> {
            Notice.take(request);
            assertEquals("blog.comment.sent", ((Notice) request.getAttribute(Notice.ATTRIBUTE)).getKey());
            assertEquals("ru", ViewSession.language(request));
        });
        assertEquals(token, this.browser.cookie, "no new cookie while the session lives");

        this.browser.send(this.second, FakeHttpServletRequest.post(), (request, response) -> {
            SessionUser.logOut(request);
            response.sendRedirect("/blog/");
        });
        assertNotEquals(token, this.browser.cookie, "the language lives on in a new session");
        this.browser.get(this.first, (request, response) -> {
            assertNull(ViewSession.account(request));
            assertEquals("ru", ViewSession.language(request));
        });
        SessionFilterTest.Browser oldCookie = new SessionFilterTest.Browser();
        oldCookie.cookie = token;
        oldCookie.get(this.first, (request, response) -> assertNull(request.getSession(false)));
        assertEquals(1, this.db.count(COUNT));
    }

    @Test
    void testAPasswordChangedElsewhereEndsTheSessionOnTheOtherInstance() throws Exception {
        logIn();
        this.db.execute("UPDATE blog.user SET u_passwordHash = ? WHERE u_id = 2",
                "$2a$10$abcdefghijklmnopqrstuuJ5qL0xJm6kd9QxH8Q1vLyQGQJ8r5v1W");

        this.browser.get(this.second, (request, response) -> {
            new AccountCheck(users(this.otherDb)).check(request);
            assertFalse(SessionUser.of(request).isPresent());
        });

        assertNull(this.browser.cookie);
        assertEquals(0, this.db.count(COUNT));
    }

    @Test
    void testLogInRotatesTheTokenAndTheOldOneOpensNothing() throws Exception {
        this.browser.get(this.first, (request, response) -> CsrfToken.of(request));
        String anonymous = this.browser.cookie;

        logIn();

        assertNotEquals(anonymous, this.browser.cookie);
        assertEquals(1, this.db.count(COUNT));
        SessionFilterTest.Browser attacker = new SessionFilterTest.Browser();
        attacker.cookie = anonymous;
        attacker.get(this.second, (request, response) -> assertNull(request.getSession(false)));
    }

    @Test
    void testAnIdleSessionExpiresOnEveryInstance() throws Exception {
        logIn();

        this.clock.advance(Duration.ofMinutes(31));
        this.browser.get(this.second, (request, response) -> assertNull(request.getSession(false)));

        assertNull(this.browser.cookie);
    }

    @Test
    void testTwoRequestsOnTwoInstancesKeepEachOthersChanges() throws Exception {
        logIn();
        SessionFilterTest.Browser tab = new SessionFilterTest.Browser();
        tab.cookie = this.browser.cookie;

        this.browser.get(this.first, (request, response) -> {
            assertTrue(SessionUser.of(request).isPresent());
            tab.send(this.second, FakeHttpServletRequest.post(), (other, otherResponse) -> {
                Notice.flash(other, Notice.success("blog.saved"));
                otherResponse.sendRedirect("/blog/");
            });
            request.getSession().setAttribute(AccessControl.TARGET_ATTRIBUTE, "/tags");
        });

        this.browser.get(this.second, (request, response) -> {
            assertEquals("/tags", request.getSession().getAttribute(AccessControl.TARGET_ATTRIBUTE));
            assertNotNull(request.getSession().getAttribute(Notice.ATTRIBUTE));
            assertTrue(SessionUser.of(request).isPresent());
        });
    }

}
