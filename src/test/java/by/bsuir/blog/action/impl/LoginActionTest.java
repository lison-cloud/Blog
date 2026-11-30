package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;

class LoginActionTest {

    /** A user service that knows one account, writer@example.com with the password "secret" */
    private static UserService userService() {
        return (UserService) Proxy.newProxyInstance(LoginActionTest.class.getClassLoader(),
                new Class<?>[] { UserService.class }, (proxy, method, args) -> {
                    if ("authenticate".equals(method.getName())) {
                        if ("writer@example.com".equals(args[0]) && "secret".equals(args[1])) {
                            User user = new User();
                            user.setId(2);
                            user.setLogin("writer");
                            user.setUserRole("writer");
                            return Optional.of(user);
                        }
                        return Optional.empty();
                    }
                    if ("getAccount".equals(method.getName()) && (long) args[0] == 2) {
                        return Optional.of(new Account(2, "writer", "writer", "stamp"));
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private final Action action = new LoginAction(userService());
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    private static FakeHttpServletRequest logIn(FakeHttpSession session, String password) {
        return FakeHttpServletRequest.post().session(session).param(Action.EMAIL_PARAM, "writer@example.com")
                .param(Action.PASSWD_PARAM, password);
    }

    @Test
    void testGetShowsTheFormEvenWithCredentials() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(new FakeHttpSession())
                .param(Action.EMAIL_PARAM, "writer@example.com").param(Action.PASSWD_PARAM, "secret");

        assertEquals(ActionResult.forward("/WEB-INF/pages/login.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        assertNull(request.session().attribute(SessionUser.ATTRIBUTE));
    }

    @Test
    void testPostLogsInUnderANewSessionIdAndGoesHome() throws Exception {
        FakeHttpSession session = new FakeHttpSession();
        String before = session.id();

        ActionResult view = this.action.execute(logIn(session, "secret").proxy(), this.response.proxy());

        assertEquals(ActionResult.home(), view);
        assertNotEquals(before, session.id());
        assertEquals("writer", ((SessionUser) session.attribute(SessionUser.ATTRIBUTE)).getLogin());
    }

    @Test
    void testPostGoesBackToThePageThatAskedForTheLogIn() throws Exception {
        // the session keeps the path inside the application
        FakeHttpSession session = new FakeHttpSession().with(AccessControl.TARGET_ATTRIBUTE,
                "/controller?action=writePost");

        ActionResult view = this.action.execute(logIn(session, "secret").proxy(), this.response.proxy());

        assertEquals(ActionResult.redirect("/controller?action=writePost"), view);
        assertNull(session.attribute(AccessControl.TARGET_ATTRIBUTE));
    }

    @Test
    void testWrongPasswordShowsTheFormWithTheMessage() throws Exception {
        FakeHttpSession session = new FakeHttpSession();
        FakeHttpServletRequest request = logIn(session, "wrong");

        assertEquals(ActionResult.forward("/WEB-INF/pages/login.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals(true, request.attribute("login_failure"));
        assertNull(session.attribute(SessionUser.ATTRIBUTE));
        assertTrue(session.id().equals("session-1"));
    }

    @Test
    void testGetRemembersTheTargetOfTheLink() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(new FakeHttpSession())
                .param(Action.TARGET_PARAM, "/blog/controller?action=postDetail&postSlug=pools");

        assertEquals(ActionResult.forward("/WEB-INF/pages/login.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals("/controller?action=postDetail&postSlug=pools",
                request.session().attribute(AccessControl.TARGET_ATTRIBUTE));
    }

    @Test
    void testLogInFromAPostsLinkGoesBackToThePost() throws Exception {
        FakeHttpSession session = new FakeHttpSession();
        this.action.execute(FakeHttpServletRequest.get().session(session)
                .param(Action.TARGET_PARAM, "/blog/controller?action=postDetail&postSlug=pools").proxy(),
                this.response.proxy());

        ActionResult view = this.action.execute(logIn(session, "secret").proxy(), this.response.proxy());

        assertEquals(ActionResult.redirect("/controller?action=postDetail&postSlug=pools"), view);
    }

    @Test
    void testExternalTargetIsIgnoredAndTheLogInGoesHome() throws Exception {
        FakeHttpSession session = new FakeHttpSession();
        for (String target : new String[] { "https://evil.example/", "//evil.example/", "/blog/../evil" }) {
            this.action.execute(FakeHttpServletRequest.get().session(session).param(Action.TARGET_PARAM, target)
                    .proxy(), this.response.proxy());
            assertNull(session.attribute(AccessControl.TARGET_ATTRIBUTE), target);
        }

        assertEquals(ActionResult.home(), this.action.execute(logIn(session, "secret").proxy(), this.response.proxy()));
    }

    @Test
    void testUnsafeTargetPlantedInTheSessionIsNotFollowed() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with(AccessControl.TARGET_ATTRIBUTE, "https://evil.example/");

        assertEquals(ActionResult.home(), this.action.execute(logIn(session, "secret").proxy(), this.response.proxy()));
    }

}
