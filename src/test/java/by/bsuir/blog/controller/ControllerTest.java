package by.bsuir.blog.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.RegisteredAction;
import by.bsuir.blog.action.impl.ActionFactoryImpl;
import by.bsuir.blog.security.Access;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;

class ControllerTest {

    private int runs;

    private final Controller controller;

    ControllerTest() {
        Action action = (request, response) -> {
            this.runs++;
            return "/WEB-INF/pages/page.jsp";
        };
        Map<String, RegisteredAction> actions = new HashMap<>();
        actions.put("page", new RegisteredAction(AccessRule.get(Access.ANYONE), action));
        actions.put("write", new RegisteredAction(AccessRule.get(Access.WRITER), action));
        actions.put("change", new RegisteredAction(AccessRule.post(Access.MEMBER), action));
        actions.put("written", new RegisteredAction(AccessRule.get(Access.ANYONE), (request, response) -> {
            this.runs++;
            return Action.RESPONSE_WRITTEN;
        }));
        this.controller = new Controller(new ActionFactoryImpl(actions));
    }

    private FakeHttpServletResponse run(FakeHttpServletRequest request) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        this.controller.service(request.proxy(), response.proxy());
        return response;
    }

    private static FakeHttpSession loggedIn(String role) {
        return new FakeHttpSession().with(SessionUser.ATTRIBUTE, new SessionUser(3, "someone", role));
    }

    /** A POST to the action "change" that carries the session's CSRF token */
    private static FakeHttpServletRequest change(FakeHttpSession session) {
        return FakeHttpServletRequest.post().param("action", "change").session(session)
                .param(CsrfToken.PARAMETER, CsrfToken.of(session.proxy()));
    }

    @Test
    void testAllowedRequestRunsTheActionAndForwardsToItsView() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "page");

        FakeHttpServletResponse response = run(request);

        assertEquals(1, this.runs);
        assertEquals("/WEB-INF/pages/page.jsp", request.forwardedTo());
        assertEquals(HttpServletResponse.SC_OK, response.status());
    }

    @Test
    void testAnActionThatWroteTheResponseIsNeitherForwardedNorRedirected() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "written");

        FakeHttpServletResponse response = run(request);

        assertEquals(1, this.runs);
        assertNull(request.forwardedTo());
        assertNull(response.redirectedTo());
        assertEquals(HttpServletResponse.SC_OK, response.status());
    }

    @Test
    void testUnknownActionIsNotFound() throws Exception {
        FakeHttpServletResponse response = run(FakeHttpServletRequest.get().param("action", "nothing"));

        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        assertEquals(0, this.runs);
    }

    @Test
    void testWrongMethodIs405WithAllowHeader() throws Exception {
        FakeHttpServletResponse response = run(
                FakeHttpServletRequest.get().param("action", "change").session(loggedIn("admin")));

        assertEquals(HttpServletResponse.SC_METHOD_NOT_ALLOWED, response.status());
        assertTrue(response.isErrorSent());
        assertEquals("POST", response.header("Allow"));
        assertEquals(0, this.runs);
    }

    @Test
    void testAnonymousGetIsSentToLogInAndRemembered() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "write");

        FakeHttpServletResponse response = run(request);

        assertEquals("/blog/controller?action=login", response.redirectedTo());
        assertEquals("/blog/controller?action=write", request.session().attribute(AccessControl.TARGET_ATTRIBUTE));
        assertEquals(0, this.runs);
    }

    @Test
    void testAnonymousPostIsSentToLogInAndNotRemembered() throws Exception {
        FakeHttpServletRequest request = change(new FakeHttpSession());

        FakeHttpServletResponse response = run(request);

        assertEquals("/blog/controller?action=login", response.redirectedTo());
        assertNull(request.session().attribute(AccessControl.TARGET_ATTRIBUTE));
        assertEquals(0, this.runs);
    }

    @Test
    void testUserWithoutTheRoleIsForbidden() throws Exception {
        FakeHttpServletResponse response = run(
                FakeHttpServletRequest.get().param("action", "write").session(loggedIn("user")));

        assertEquals(HttpServletResponse.SC_FORBIDDEN, response.status());
        assertTrue(response.isErrorSent());
        assertEquals(0, this.runs);
    }

    @Test
    void testPostWithoutTheTokenIsForbiddenAndDoesNotRun() throws Exception {
        FakeHttpServletResponse missing = run(
                FakeHttpServletRequest.post().param("action", "change").session(loggedIn("admin")));
        FakeHttpServletResponse wrong = run(FakeHttpServletRequest.post().param("action", "change")
                .session(loggedIn("admin")).param(CsrfToken.PARAMETER, "guess"));

        assertEquals(HttpServletResponse.SC_FORBIDDEN, missing.status());
        assertEquals(HttpServletResponse.SC_FORBIDDEN, wrong.status());
        assertTrue(wrong.isErrorSent());
        assertEquals(0, this.runs);
    }

    @Test
    void testPostWithTheTokenRuns() throws Exception {
        run(change(loggedIn("user")));

        assertEquals(1, this.runs);
    }

    @Test
    void testUserWithTheRoleRunsTheAction() throws Exception {
        FakeHttpServletResponse response = run(
                FakeHttpServletRequest.get().param("action", "write").session(loggedIn("writer")));

        assertFalse(response.isErrorSent());
        assertEquals(1, this.runs);
    }

}
