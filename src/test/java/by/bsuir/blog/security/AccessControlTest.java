package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.security.AccessControl.Verdict;

class AccessControlTest {

    private static final SessionUser ADMIN = new SessionUser(1, "admin", "admin");
    private static final SessionUser WRITER = new SessionUser(2, "writer", "writer");
    private static final SessionUser USER = new SessionUser(6, "Andrey2008", "user");

    /**
     * A request by this user (null: anonymous, with a session as LocaleFilter creates one) that
     * carries the session's CSRF token, as the application's forms do
     */
    private static FakeHttpServletRequest request(String method, SessionUser user) {
        FakeHttpSession session = new FakeHttpSession().with(CsrfToken.ATTRIBUTE, "token");
        if (user != null) {
            session.with(SessionUser.ATTRIBUTE, user);
        }
        return new FakeHttpServletRequest(method).session(session).param(CsrfToken.PARAMETER, "token");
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
    void testPostWithoutTheRightTokenIsRefusedForEveryone() {
        AccessRule rule = AccessRule.post(Access.ANYONE);
        for (SessionUser user : new SessionUser[] { null, USER, ADMIN }) {
            FakeHttpServletRequest missing = request("POST", user).param(CsrfToken.PARAMETER, null);
            FakeHttpServletRequest wrong = request("POST", user).param(CsrfToken.PARAMETER, "tokem");
            FakeHttpServletRequest longer = request("POST", user).param(CsrfToken.PARAMETER, "token2");
            assertEquals(Verdict.BAD_TOKEN, AccessControl.check(rule, missing.proxy()));
            assertEquals(Verdict.BAD_TOKEN, AccessControl.check(rule, wrong.proxy()));
            assertEquals(Verdict.BAD_TOKEN, AccessControl.check(rule, longer.proxy()));
            assertEquals(Verdict.ALLOW, AccessControl.check(rule, request("POST", user).proxy()));
        }
        // no session, so no token to match: also what a forged POST without the cookie looks like
        assertEquals(Verdict.BAD_TOKEN,
                AccessControl.check(rule, FakeHttpServletRequest.post().param(CsrfToken.PARAMETER, "token").proxy()));
        // the session has no token yet
        assertEquals(Verdict.BAD_TOKEN, AccessControl.check(rule, FakeHttpServletRequest.post()
                .session(new FakeHttpSession()).param(CsrfToken.PARAMETER, "token").proxy()));
    }

    @Test
    void testTokenIsCheckedBeforeTheUser() {
        FakeHttpServletRequest anonymous = FakeHttpServletRequest.post().session(new FakeHttpSession());
        assertEquals(Verdict.BAD_TOKEN, AccessControl.check(AccessRule.post(Access.MEMBER), anonymous.proxy()));
    }

    @Test
    void testGetNeedsNoToken() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(new FakeHttpSession());
        assertEquals(Verdict.ALLOW, AccessControl.check(AccessRule.getAndPost(Access.ANYONE), request.proxy()));
    }

    @Test
    void testWrongMethodIsRefusedBeforeAnythingElse() {
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.post(Access.MEMBER), "GET", null));
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.post(Access.MEMBER), "GET", ADMIN));
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.get(Access.ANYONE), "POST", null));
        assertEquals(Verdict.WRONG_METHOD,
                AccessControl.check(AccessRule.get(Access.ANYONE), FakeHttpServletRequest.post().proxy()));
        assertEquals(Verdict.WRONG_METHOD, check(AccessRule.get(Access.WRITER), "PUT", WRITER));
        assertEquals(Verdict.ALLOW, check(AccessRule.get(Access.ANYONE), "HEAD", null));
    }

    @Test
    void testControllerAddressesAreSafeTargets() {
        for (String target : new String[] { "/blog/controller", "/blog/controller?action=writePost",
                "/blog/controller?action=postDetail&postSlug=puly-soedineniy",
                "/blog/controller?action=userComment&userLogin=%D0%90%D0%BD%D1%8F" }) {
            assertEquals(target, AccessControl.safeTarget(target).orElse(null), target);
        }
    }

    @Test
    void testExternalAndOddTargetsAreRefused() {
        for (String target : new String[] { null, "", "https://evil.example/", "http://localhost:8080/blog/controller",
                "//evil.example/blog/controller", "/\\evil.example", "\\\\evil.example", "javascript:alert(1)",
                "/blog", "/blog/", "/blog/css/main.css", "/other/controller", "/blog/controllerX",
                "/blog/controller/../../evil", "/blog/controller?a=1//evil.example", "/blog/controller?a=1\r\nSet-Cookie:x=y",
                "/blog/controller?a=<script>", "/blog/controller?a=1 b", "blog/controller?action=login",
                " /blog/controller" }) {
            assertFalse(AccessControl.safeTarget(target).isPresent(), String.valueOf(target));
        }
    }

    @Test
    void testRememberTargetIgnoresAnUnsafeOne() {
        FakeHttpSession session = new FakeHttpSession();

        AccessControl.rememberTarget(session.proxy(), "https://evil.example/");
        assertNull(session.attribute(AccessControl.TARGET_ATTRIBUTE));

        AccessControl.rememberTarget(session.proxy(), "/blog/controller?action=postDetail&postSlug=a");
        assertEquals("/blog/controller?action=postDetail&postSlug=a", session.attribute(AccessControl.TARGET_ATTRIBUTE));
    }

    @Test
    void testTakeTargetRemovesItAndFallsBackToHome() {
        FakeHttpSession session = new FakeHttpSession().with(AccessControl.TARGET_ATTRIBUTE, "/blog/controller?action=x");

        assertEquals("/blog/controller?action=x", AccessControl.takeTarget(session.proxy()));
        assertNull(session.attribute(AccessControl.TARGET_ATTRIBUTE));
        assertEquals(AccessControl.HOME, AccessControl.takeTarget(session.proxy()));

        session.with(AccessControl.TARGET_ATTRIBUTE, "//evil.example/");
        assertEquals(AccessControl.HOME, AccessControl.takeTarget(session.proxy()));
        assertTrue(AccessControl.HOME.startsWith("/blog"));
    }

}
