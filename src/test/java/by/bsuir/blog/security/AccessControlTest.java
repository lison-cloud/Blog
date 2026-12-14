package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.http.HttpServletRequest;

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

    /** A request to the application under this context path */
    private static HttpServletRequest under(String contextPath) {
        return FakeHttpServletRequest.get().contextPath(contextPath).proxy();
    }

    @Test
    void testControllerAddressesAreSafeTargetsAndBecomePathsInsideTheApplication() {
        for (String path : new String[] { "/controller", "/controller?action=writePost",
                "/controller?action=postDetail&postSlug=puly-soedineniy",
                "/controller?action=userComment&userLogin=%D0%90%D0%BD%D1%8F" }) {
            assertEquals(path, AccessControl.safeTarget(under("/blog"), "/blog" + path).orElse(null), path);
            assertEquals(path, AccessControl.safeTarget(under("/journal"), "/journal" + path).orElse(null), path);
            assertEquals(path, AccessControl.safeTarget(under(""), path).orElse(null), path);
        }
    }

    @Test
    void testReadableAddressesAreSafeTargetsAndBecomePathsInsideTheApplication() {
        for (String path : new String[] { "/", "/?page=2", "/post/597959", "/post/%D0%BF%D1%80%D0%B8%D0%B2%D0%B5%D1%82",
                "/category/develop?page=2", "/tag/Big%20Data", "/tag/C%2B%2B", "/tag/C++", "/tag/CI/CD",
                "/tag/100%25", "/author/writer", "/author/writer/posts?page=2", "/author/%D0%90%D0%BD%D1%8F/comments",
                "/archive/2022/01", "/tags", "/about", "/search?q=java+8&page=2" }) {
            assertEquals(path, AccessControl.safeTarget(under("/blog"), "/blog" + path).orElse(null), path);
            assertEquals(path, AccessControl.safeTarget(under("/journal"), "/journal" + path).orElse(null), path);
            assertEquals(path, AccessControl.safeTarget(under(""), path).orElse(null), path);
        }
    }

    @Test
    void testExternalAndOddTargetsAreRefused() {
        for (String target : new String[] { null, "", "https://evil.example/", "http://localhost:8080/blog/controller",
                "//evil.example/blog/controller", "/\\evil.example", "\\\\evil.example", "javascript:alert(1)",
                "/blog", "/blog/css/main.css", "/blog/js/menu.js", "/blog/post", "/blog/post/a/b",
                "/blog/post/a%2Fb", "/blog/post/%2E%2E", "/blog/tag/a/../../evil", "/blog/post/a?x=<b>",
                "/blog/post/a\r\nSet-Cookie:x=y", "/blog//post/a", "/blog/post//a", "/blog/unknown", "/other/controller", "/blog/controllerX",
                "/blog/controller/../../evil", "/blog/controller?a=1//evil.example", "/blog/controller?a=1\r\nSet-Cookie:x=y",
                "/blog/controller?a=<script>", "/blog/controller?a=1 b", "blog/controller?action=login",
                " /blog/controller", "/blogx/controller", "/blog//controller" }) {
            assertFalse(AccessControl.safeTarget(under("/blog"), target).isPresent(), String.valueOf(target));
        }
    }

    @Test
    void testATargetMustBeUnderTheRequestsOwnContextPath() {
        assertFalse(AccessControl.safeTarget(under("/journal"), "/blog/controller?action=x").isPresent());
        assertFalse(AccessControl.safeTarget(under("/blog"), "/journal/controller?action=x").isPresent());
        assertFalse(AccessControl.safeTarget(under(""), "//evil.example/controller").isPresent());
        assertFalse(AccessControl.safeTarget(under(""), "/blog/controller").isPresent());
        assertFalse(AccessControl.safeTarget(under("/journal"), "/blog/post/a").isPresent());
        assertFalse(AccessControl.safeTarget(under(""), "//evil.example/post/a").isPresent());
        assertFalse(AccessControl.safeTarget(under("/blog"), "/blogger/post/a").isPresent());
    }

    @Test
    void testRememberTargetKeepsAPathInsideTheApplicationAndIgnoresAnUnsafeOne() {
        FakeHttpSession session = new FakeHttpSession();
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(session);

        AccessControl.rememberTarget(request.proxy(), "https://evil.example/");
        assertNull(session.attribute(AccessControl.TARGET_ATTRIBUTE));

        AccessControl.rememberTarget(request.proxy(), "/blog/controller?action=postDetail&postSlug=a");
        assertEquals("/controller?action=postDetail&postSlug=a", session.attribute(AccessControl.TARGET_ATTRIBUTE));

        AccessControl.rememberTarget(request.proxy(), "/blog/post/a");
        assertEquals("/post/a", session.attribute(AccessControl.TARGET_ATTRIBUTE));
    }

    @Test
    void testTakeTargetRemovesItAndGivesNothingForNoneOrAnUnsafeOne() {
        FakeHttpSession session = new FakeHttpSession().with(AccessControl.TARGET_ATTRIBUTE, "/controller?action=x");

        assertEquals("/controller?action=x", AccessControl.takeTarget(session.proxy()).orElse(null));
        assertNull(session.attribute(AccessControl.TARGET_ATTRIBUTE));
        assertFalse(AccessControl.takeTarget(session.proxy()).isPresent());

        session.with(AccessControl.TARGET_ATTRIBUTE, "//evil.example/");
        assertFalse(AccessControl.takeTarget(session.proxy()).isPresent());
        session.with(AccessControl.TARGET_ATTRIBUTE, "https://evil.example/controller");
        assertFalse(AccessControl.takeTarget(session.proxy()).isPresent());

        session.with(AccessControl.TARGET_ATTRIBUTE, "/tag/C%2B%2B?page=2");
        assertEquals("/tag/C%2B%2B?page=2", AccessControl.takeTarget(session.proxy()).orElse(null));
        session.with(AccessControl.TARGET_ATTRIBUTE, "/post/a%2F..%2F..%2Fevil");
        assertFalse(AccessControl.takeTarget(session.proxy()).isPresent());
    }

}
