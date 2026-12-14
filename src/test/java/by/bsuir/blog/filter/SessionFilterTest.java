package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.repository.FakeSessionRepository;
import by.bsuir.blog.repository.exception.SessionRepositoryException;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.SessionService;
import by.bsuir.blog.service.impl.MovingClock;
import by.bsuir.blog.service.impl.SessionServiceImpl;
import by.bsuir.blog.session.SessionAttributes;
import by.bsuir.blog.session.SessionState;
import by.bsuir.blog.session.SessionStoreException;
import by.bsuir.blog.view.Notice;
import by.bsuir.blog.view.ViewSession;

/**
 * The session store as the application meets it: requests through {@link SessionFilter} over a
 * {@link SessionServiceImpl} on the in-memory table, with a browser that keeps the cookie.
 */
class SessionFilterTest {

    private static final Account WRITER = new Account(2, "writer", SessionUser.WRITER, "stamp-2");

    /** What a request does inside the filter */
    interface Handler {
        void handle(HttpServletRequest request, HttpServletResponse response) throws Exception;
    }

    /** A browser: keeps the session cookie the responses give it, and sends it */
    static final class Browser {
        String cookie;

        FakeHttpServletResponse send(SessionFilter filter, FakeHttpServletRequest request, Handler handler)
                throws Exception {
            if (this.cookie != null) {
                request.cookie(SessionState.COOKIE, this.cookie);
            }
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            filter.doFilter(request.proxy(), response.proxy(), (req, resp) -> {
                try {
                    handler.handle((HttpServletRequest) req, (HttpServletResponse) resp);
                } catch (RuntimeException | java.io.IOException e) {
                    throw e;
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            for (Cookie given : response.cookies()) {
                if (SessionState.COOKIE.equals(given.getName())) {
                    this.cookie = given.getMaxAge() == 0 ? null : given.getValue();
                }
            }
            return response;
        }

        FakeHttpServletResponse get(SessionFilter filter, Handler handler) throws Exception {
            return send(filter, FakeHttpServletRequest.get(), handler);
        }
    }

    private final FakeSessionRepository table = new FakeSessionRepository();
    private final MovingClock clock = new MovingClock(Instant.parse("2026-12-14T10:00:00Z"));
    private final SessionService service = new SessionServiceImpl(this.table, this.clock, new SecureRandom(),
            Duration.ofMinutes(30));
    private final SessionFilter filter = new SessionFilter(this.service);
    private final Browser browser = new Browser();

    /** The attributes stored for the browser's session */
    private Map<String, Object> stored(String token) {
        SessionRow row = this.table.row(this.service.id(token)).orElseThrow(AssertionError::new);
        return SessionAttributes.decode(row.getData());
    }

    /** Gives the browser a session with the language ru, and forgets the statements this cost */
    private void withSession() throws Exception {
        this.browser.get(this.filter, (request, response) -> request.getSession().setAttribute("lang", "ru"));
        assertNotNull(this.browser.cookie);
        this.table.statements();
    }

    private static Cookie only(List<Cookie> cookies) {
        assertEquals(1, cookies.size(), "cookies set");
        return cookies.get(0);
    }

    @Test
    void testARequestWithoutTheCookieCostsNoStatementAndGetsNoCookie() throws Exception {
        FakeHttpServletResponse response = this.browser.get(this.filter, (request, resp) -> {
            assertNull(request.getSession(false));
            assertFalse(SessionUser.of(request).isPresent());
            assertEquals("en", ViewSession.language(request));
            assertNull(request.getRequestedSessionId());
            assertFalse(request.isRequestedSessionIdValid());
            resp.getWriter().write("<html>");
            resp.sendRedirect("/blog/");
        });

        assertEquals(0, this.table.statements());
        assertTrue(response.cookies().isEmpty());
    }

    @Test
    void testANewSessionIsStoredBeforeTheRedirectGoesOutAndItsCookieIsSent() throws Exception {
        FakeHttpServletResponse response = this.browser.get(this.filter, (request, resp) -> {
            HttpSession session = request.getSession();
            assertTrue(session.isNew());
            session.setAttribute("lang", "ru");
            assertEquals(0, this.table.size());
            resp.sendRedirect("/blog/");
            // the fake records the redirect after the wrapper has written the session
            assertEquals(1, this.table.size());
        });

        Cookie cookie = only(response.cookies());
        assertEquals("BLOG_SESSION", cookie.getName());
        assertTrue(this.service.isToken(cookie.getValue()));
        assertEquals("/blog", cookie.getPath());
        assertTrue(cookie.isHttpOnly());
        assertFalse(cookie.getSecure());
        assertEquals("Lax", cookie.getAttribute("SameSite"));
        assertEquals(-1, cookie.getMaxAge(), "a browser-session cookie; the store ends the session");
        assertEquals("ru", stored(cookie.getValue()).get("lang"));
        // INSERT and the deletion of expired sessions
        assertEquals(2, this.table.statements());
    }

    @Test
    void testTheCookieIsSecureOverHttpsAndCoversTheRootContext() throws Exception {
        FakeHttpServletResponse response = this.browser.send(this.filter,
                FakeHttpServletRequest.get().server("https", "blog.example", 443).contextPath(""),
                (request, resp) -> request.getSession().setAttribute("lang", "en"));

        Cookie cookie = only(response.cookies());
        assertTrue(cookie.getSecure());
        assertEquals("/", cookie.getPath());
    }

    @Test
    void testTheSessionIsStoredBeforeTheFirstByteOfTheBody() throws Exception {
        FakeHttpServletResponse response = this.browser.get(this.filter, (request, resp) -> {
            CsrfToken.of(request);
            resp.getWriter().write("<form>");
            assertEquals(1, this.table.size());
            // what the body brings later goes out with it
            resp.getWriter().print("</form>");
        });

        assertEquals(1, response.cookies().size());
        assertEquals(2, this.table.statements());
    }

    @Test
    void testASessionCannotBeCreatedOnceTheResponseIsCommitted() throws Exception {
        this.browser.get(this.filter, (request, response) -> {
            response.flushBuffer();
            assertThrows(IllegalStateException.class, () -> request.getSession());
        });

        assertEquals(0, this.table.size());
    }

    @Test
    void testTheNextRequestReadsTheSessionInOneStatementAndWritesNothingUnchanged() throws Exception {
        withSession();

        FakeHttpServletResponse response = this.browser.get(this.filter, (request, resp) -> {
            assertEquals("ru", ViewSession.language(request));
            assertEquals("ru", request.getSession(false).getAttribute("lang"));
            assertFalse(request.getSession().isNew());
            assertTrue(request.isRequestedSessionIdValid());
            assertEquals(request.getSession().getId(), request.getRequestedSessionId());
            request.getSession().setAttribute("lang", "ru");
            resp.getWriter().write("<html>");
        });

        assertEquals(1, this.table.statements());
        assertTrue(response.cookies().isEmpty());
    }

    @Test
    void testTheIdIsTheTokensHashNotTheToken() throws Exception {
        withSession();

        this.browser.get(this.filter, (request, response) -> {
            String id = request.getSession().getId();
            assertNotEquals(this.browser.cookie, id);
            assertEquals(this.service.id(this.browser.cookie), id);
        });
    }

    @Test
    void testTheExpiryOfAnUnchangedSessionMovesAtMostOnceAMinute() throws Exception {
        withSession();

        this.clock.advance(Duration.ofSeconds(30));
        this.browser.get(this.filter, (request, response) -> request.getSession(false));
        assertEquals(1, this.table.statements());

        this.clock.advance(Duration.ofSeconds(31));
        this.browser.get(this.filter, (request, response) -> request.getSession(false));
        assertEquals(2, this.table.statements());
        assertEquals(Instant.parse("2026-12-14T10:31:01Z"),
                this.table.row(this.service.id(this.browser.cookie)).get().getExpiresAt().toInstant());

        // a request that does not ask for its session neither reads nor touches it
        this.clock.advance(Duration.ofMinutes(5));
        this.browser.get(this.filter, (request, response) -> response.getWriter().write("body { }"));
        assertEquals(0, this.table.statements());
    }

    @Test
    void testAnIdleSessionExpires() throws Exception {
        withSession();

        this.clock.advance(Duration.ofMinutes(30));
        FakeHttpServletResponse response = this.browser.get(this.filter,
                (request, resp) -> assertNull(request.getSession(false)));

        assertEquals(0, only(response.cookies()).getMaxAge(), "the stale cookie is cleared");
        assertNull(this.browser.cookie);
    }

    @Test
    void testAnUnknownCookieIsNoSessionAndIsCleared() throws Exception {
        this.browser.cookie = this.service.newToken();

        FakeHttpServletResponse response = this.browser.get(this.filter, (request, resp) -> {
            assertNull(request.getSession(false));
            assertFalse(request.isRequestedSessionIdValid());
        });

        assertEquals(1, this.table.statements());
        Cookie cleared = only(response.cookies());
        assertEquals(0, cleared.getMaxAge());
        assertEquals("/blog", cleared.getPath());
    }

    @Test
    void testAMalformedCookieCostsNoStatement() throws Exception {
        this.browser.cookie = "0123456789ABCDEF";

        this.browser.get(this.filter, (request, resp) -> assertNull(request.getSession(false)));

        assertEquals(0, this.table.statements());
        assertNull(this.browser.cookie);
    }

    @Test
    void testATokenChosenByAnAttackerNeverBecomesASession() throws Exception {
        String planted = this.service.newToken();
        this.browser.cookie = planted;

        this.browser.get(this.filter, (request, response) -> {
            HttpSession session = request.getSession();
            assertTrue(session.isNew());
            session.setAttribute(SessionUser.LANGUAGE_ATTRIBUTE, "ru");
        });

        assertNotEquals(planted, this.browser.cookie);
        assertFalse(this.table.row(this.service.id(planted)).isPresent());
        assertEquals("ru", stored(this.browser.cookie).get("lang"));
    }

    @Test
    void testLogInMovesTheSessionToANewTokenWithANewCsrfToken() throws Exception {
        this.browser.get(this.filter, (request, response) -> CsrfToken.of(request));
        String before = this.browser.cookie;
        String csrf = (String) stored(before).get(CsrfToken.ATTRIBUTE);
        this.table.statements();

        FakeHttpServletResponse response = this.browser.send(this.filter, FakeHttpServletRequest.post(),
                (request, resp) -> {
                    SessionUser.logIn(request, WRITER);
                    resp.sendRedirect("/blog/");
                });

        // SELECT, and one UPDATE that moves the row and writes the attributes
        assertEquals(2, this.table.statements());
        assertNotEquals(before, this.browser.cookie);
        assertEquals(1, response.cookies().size());
        assertFalse(this.service.find(before).isPresent(), "the old token opens nothing");
        Map<String, Object> after = stored(this.browser.cookie);
        assertEquals(SessionUser.of(WRITER), after.get(SessionUser.ATTRIBUTE));
        assertNotEquals(csrf, after.get(CsrfToken.ATTRIBUTE));
        assertEquals(1, this.table.size());
    }

    @Test
    void testLogOutDeletesTheSessionAndANewOneKeepsOnlyTheLanguage() throws Exception {
        withSession();
        String before = this.browser.cookie;
        this.browser.send(this.filter, FakeHttpServletRequest.post(),
                (request, response) -> SessionUser.logIn(request, WRITER));
        String loggedIn = this.browser.cookie;

        this.browser.send(this.filter, FakeHttpServletRequest.post(), (request, response) -> {
            SessionUser.logOut(request);
            response.sendRedirect("/blog/");
        });

        assertNotEquals(before, this.browser.cookie);
        assertNotEquals(loggedIn, this.browser.cookie);
        assertFalse(this.service.find(loggedIn).isPresent());
        assertEquals(Map.of("lang", "ru"), stored(this.browser.cookie));
        assertEquals(1, this.table.size());
    }

    @Test
    void testLogOutWithoutALanguageClearsTheCookie() throws Exception {
        this.browser.send(this.filter, FakeHttpServletRequest.post(),
                (request, response) -> SessionUser.logIn(request, WRITER));

        FakeHttpServletResponse response = this.browser.send(this.filter, FakeHttpServletRequest.post(),
                (request, resp) -> {
                    SessionUser.logOut(request);
                    assertNull(request.getSession(false));
                    resp.sendRedirect("/blog/");
                });

        assertEquals(0, only(response.cookies()).getMaxAge());
        assertNull(this.browser.cookie);
        assertEquals(0, this.table.size());
    }

    @Test
    void testAnAttributeWithoutACodecIsRefusedWhenSet() throws Exception {
        this.browser.get(this.filter, (request, response) -> assertThrows(IllegalArgumentException.class,
                () -> request.getSession().setAttribute("cart", "3 books")));
    }

    @Test
    void testTwoInstancesSeeTheSameSession() throws Exception {
        // two Tomcats: their own filter and service, one database
        SessionFilter other = new SessionFilter(new SessionServiceImpl(this.table, this.clock, new SecureRandom(),
                Duration.ofMinutes(30)));
        this.browser.send(this.filter, FakeHttpServletRequest.post(),
                (request, response) -> SessionUser.logIn(request, WRITER));

        this.browser.get(other, (request, response) -> {
            assertEquals("writer", SessionUser.current(request).getLogin());
            request.getSession().setAttribute("lang", "ru");
        });
        this.browser.get(this.filter, (request, response) -> assertEquals("ru", ViewSession.language(request)));
        this.browser.send(this.filter, FakeHttpServletRequest.post(), (request, response) -> {
            SessionUser.logOut(request);
            response.sendRedirect("/blog/");
        });
        this.browser.get(other, (request, response) -> {
            assertFalse(SessionUser.of(request).isPresent());
            assertEquals("ru", ViewSession.language(request));
        });
    }

    @Test
    void testTwoRequestsOfOneSessionKeepEachOthersChanges() throws Exception {
        withSession();
        Browser tab = new Browser();
        tab.cookie = this.browser.cookie;

        this.browser.get(this.filter, (request, response) -> {
            assertEquals("ru", request.getSession().getAttribute("lang"));
            // meanwhile, a form sent from another tab leaves a notice
            tab.send(this.filter, FakeHttpServletRequest.post(), (other, otherResponse) -> {
                Notice.flash(other, Notice.success("blog.saved"));
                otherResponse.sendRedirect("/blog/");
            });
            request.getSession().setAttribute(AccessControl.TARGET_ATTRIBUTE, "/about");
        });

        Map<String, Object> stored = stored(this.browser.cookie);
        assertEquals("/about", stored.get(AccessControl.TARGET_ATTRIBUTE));
        assertEquals("blog.saved", ((Notice) stored.get(Notice.ATTRIBUTE)).getKey());
        assertEquals("ru", stored.get("lang"));
        assertEquals(3, this.table.row(this.service.id(this.browser.cookie)).get().getVersion());
    }

    @Test
    void testASessionEndedByAnotherRequestIsNotBroughtBack() throws Exception {
        this.browser.send(this.filter, FakeHttpServletRequest.post(),
                (request, response) -> SessionUser.logIn(request, WRITER));
        Browser tab = new Browser();
        tab.cookie = this.browser.cookie;

        this.browser.get(this.filter, (request, response) -> {
            assertTrue(SessionUser.of(request).isPresent());
            tab.send(this.filter, FakeHttpServletRequest.post(), (other, otherResponse) -> {
                SessionUser.logOut(other);
                otherResponse.sendRedirect("/blog/");
            });
            request.getSession().setAttribute(AccessControl.TARGET_ATTRIBUTE, "/");
        });

        assertEquals(0, this.table.size(), "the log-out stands");
        assertNull(this.browser.cookie);
    }

    @Test
    void testTheErrorPageOfARequestSeesItsSessionWithoutReadingItAgain() throws Exception {
        withSession();
        FakeHttpServletRequest request = FakeHttpServletRequest.get().cookie(SessionState.COOKIE,
                this.browser.cookie);
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        this.filter.doFilter(request.proxy(), response.proxy(), (req, resp) -> {
            ((HttpServletRequest) req).getSession(false);
            ((HttpServletResponse) resp).sendError(404);
        });
        Object state = request.attribute(SessionState.ATTRIBUTE);
        request.dispatcherType(DispatcherType.ERROR);
        this.filter.doFilter(request.proxy(), response.proxy(),
                (req, resp) -> assertEquals("ru", ViewSession.language((HttpServletRequest) req)));

        assertSame(state, request.attribute(SessionState.ATTRIBUTE));
        assertEquals(1, this.table.statements());
    }

    @Test
    void testAStoreThatCannotBeReadFailsTheRequestAndLeavesItWithoutASession() throws Exception {
        withSession();
        this.table.failWith(new SessionRepositoryException("Communications link failure"));

        this.browser.get(this.filter, (request, response) -> {
            assertThrows(SessionStoreException.class, () -> request.getSession(false));
            // the error page then renders for an anonymous reader
            assertNull(request.getSession(false));
            assertThrows(SessionStoreException.class, () -> request.getSession());
        });
        assertNotNull(this.browser.cookie, "a failure is no reason to forget the session");
    }

    @Test
    void testAStoreThatCannotBeWrittenFailsTheRedirect() throws Exception {
        this.table.failWith(new SessionRepositoryException("Communications link failure"));

        FakeHttpServletResponse response = this.browser.get(this.filter, (request, resp) -> {
            request.getSession().setAttribute("lang", "ru");
            assertThrows(java.io.IOException.class, () -> resp.sendRedirect("/blog/"));
        });

        assertNull(response.redirectedTo());
        assertTrue(response.cookies().isEmpty());
    }

    @Test
    void testWebXmlMapsTheFilterAfterEncodingAndLog4jAndBeforeTheLanguageAndToTheErrorPages() throws Exception {
        String webXml = new String(Files.readAllBytes(Paths.get("src", "main", "webapp", "WEB-INF", "web.xml")),
                StandardCharsets.UTF_8);
        List<String> order = new ArrayList<>();
        List<String> sessionMappings = new ArrayList<>();
        Matcher mapping = Pattern.compile("<filter-mapping>\\s*<filter-name>(\\w+)</filter-name>(.*?)</filter-mapping>",
                Pattern.DOTALL).matcher(webXml);
        while (mapping.find()) {
            order.add(mapping.group(1));
            if ("sessionFilter".equals(mapping.group(1))) {
                sessionMappings.add(mapping.group(2).replaceAll("\\s+", ""));
            }
        }

        // the security headers and the static cache come before it and touch no session (WebXmlTest)
        assertEquals(List.of("encodingFilter", "securityHeadersFilter", "staticCacheFilter", "log4jServletFilter",
                "sessionFilter", "sessionFilter", "localeFilter"), order);
        // the requests LocaleFilter sees (the controller's and the router's), then every error page
        assertEquals(List.of("<url-pattern>/controller</url-pattern><servlet-name>router</servlet-name>",
                "<url-pattern>/*</url-pattern><dispatcher>ERROR</dispatcher>"), sessionMappings);
        assertTrue(webXml.contains("<filter-class>by.bsuir.blog.filter.SessionFilter</filter-class>"));
        // Tomcat's own sessions are not used: no timeout of theirs to mistake for the store's
        assertFalse(webXml.contains("<session-timeout>"));
    }
}
