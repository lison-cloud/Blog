package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.security.AccessControl.Verdict;

class AccessControlTest {

    private static final SessionUser ADMIN = new SessionUser(1, "admin", "admin");
    private static final SessionUser WRITER = new SessionUser(2, "writer", "writer");
    private static final SessionUser USER = new SessionUser(6, "Andrey2008", "user");

    /** A request by this user (null: anonymous, with a session as LocaleFilter creates one) */
    private static FakeHttpServletRequest request(String method, SessionUser user) {
        FakeHttpSession session = new FakeHttpSession();
        if (user != null) {
            session.with(SessionUser.ATTRIBUTE, user);
        }
        return new FakeHttpServletRequest(method).session(session);
    }

    private static Verdict check(AccessRule rule, String method, SessionUser user) {
        return AccessControl.check(rule, request(method, user).proxy());
    }

    @Test
    void testAnyoneMayRunAnAnyoneAction() {
        AccessRule rule = AccessRule.get(Access.ANYONE);
        assertEquals(Verdict.ALLOW, check(rule, "GET", null));
        assertEquals(Verdict.ALLOW, check(rule, "GET", USER));
        assertEquals(Verdict.ALLOW, check(rule, "GET", ADMIN));
        assertEquals(Verdict.ALLOW, AccessControl.check(rule, FakeHttpServletRequest.get().proxy()));
    }

    @Test
    void testMemberActionSendsAnonymousToLogInAndAllowsEveryRole() {
        AccessRule rule = AccessRule.post(Access.MEMBER);
        assertEquals(Verdict.LOG_IN, check(rule, "POST", null));
        assertEquals(Verdict.LOG_IN, AccessControl.check(rule, FakeHttpServletRequest.post().proxy()));
        assertEquals(Verdict.ALLOW, check(rule, "POST", USER));
        assertEquals(Verdict.ALLOW, check(rule, "POST", WRITER));
        assertEquals(Verdict.ALLOW, check(rule, "POST", ADMIN));
    }

    @Test
    void testWriterActionForbidsUsers() {
        AccessRule rule = AccessRule.get(Access.WRITER);
        assertEquals(Verdict.LOG_IN, check(rule, "GET", null));
        assertEquals(Verdict.FORBIDDEN, check(rule, "GET", USER));
        assertEquals(Verdict.ALLOW, check(rule, "GET", WRITER));
        assertEquals(Verdict.ALLOW, check(rule, "GET", ADMIN));
    }

    @Test
    void testAdminActionForbidsWritersAndUsers() {
        AccessRule rule = AccessRule.post(Access.ADMIN);
        assertEquals(Verdict.LOG_IN, check(rule, "POST", null));
        assertEquals(Verdict.FORBIDDEN, check(rule, "POST", USER));
        assertEquals(Verdict.FORBIDDEN, check(rule, "POST", WRITER));
        assertEquals(Verdict.ALLOW, check(rule, "POST", ADMIN));
    }

    @Test
    void testWrongMethodIsRefusedBeforeAnythingElse() {
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.post(Access.MEMBER), "GET", null));
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.post(Access.MEMBER), "GET", ADMIN));
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.get(Access.ANYONE), "POST", null));
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.get(Access.WRITER), "PUT", WRITER));
        assertEquals(Verdict.ALLOW, check(AccessRule.get(Access.ANYONE), "HEAD", null));
    }

}
