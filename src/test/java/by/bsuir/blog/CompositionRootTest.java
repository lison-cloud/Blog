package by.bsuir.blog;

import static by.bsuir.blog.security.Access.ADMIN;
import static by.bsuir.blog.security.Access.ANYONE;
import static by.bsuir.blog.security.Access.MEMBER;
import static by.bsuir.blog.security.Access.WRITER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.action.RegisteredAction;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.security.Access;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.AccessControl.Verdict;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;

class CompositionRootTest {

    /** Every action name the views link to or post to, as they spell it */
    private static final String[] VIEW_ACTIONS = { "latestPost", "login", "logout", "signUp", "postDetail",
            "userProfile", "userPost", "userComment", "userHome", "writePost", "sendPost", "sendComment",
            "deleteComment", "editComment", "updateComment", "editPost", "updatePost", "deletePost", "relatedPost", "settings", "updateProfile",
            "updateAccount", "changePassword", "tags", "adminUsers", "changeRole", "resetPassword", "deleteUser", "adminCategories", "createCategory", "renameCategory",
            "deleteCategory", "adminTags", "renameTag", "deleteTag", "mergeTag", "pinPost", "unpinPost", "archive", "about",
            "adminComments", "approveComment", "deleteWaitingComment", "writerRequest", "sendWriterRequest",
            "adminWriterRequests", "approveWriterRequest", "declineWriterRequest", "likePost", "unlikePost", "savePost", "unsavePost", "saved" };

    private static final String GET = "GET";
    private static final String POST = "POST";

    /** The access table: every registered action, who may run it, and the methods it accepts */
    private static final Map<String, Expected> TABLE = new LinkedHashMap<>();

    static {
        expect("", ANYONE, GET);
        expect("latestpost", ANYONE, GET);
        expect("postdetail", ANYONE, GET);
        expect("relatedpost", ANYONE, GET);
        expect("search", ANYONE, GET);
        expect("archive", ANYONE, GET);
        expect("tags", ANYONE, GET);
        expect("rss", ANYONE, GET);
        expect("sitemap", ANYONE, GET);
        expect("robots", ANYONE, GET);
        expect("about", ANYONE, GET);
        expect("userprofile", ANYONE, GET);
        expect("userpost", ANYONE, GET);
        expect("usercomment", ANYONE, GET);
        expect("login", ANYONE, GET, POST);
        expect("signup", ANYONE, GET, POST);
        expect("logout", MEMBER, POST);
        expect("userhome", MEMBER, GET);
        expect("settings", MEMBER, GET);
        expect("updateprofile", MEMBER, POST);
        expect("updateaccount", MEMBER, POST);
        expect("changepassword", MEMBER, POST);
        expect("sendcomment", MEMBER, POST);
        expect("deletecomment", MEMBER, POST);
        expect("likepost", MEMBER, POST);
        expect("unlikepost", MEMBER, POST);
        expect("savepost", MEMBER, POST);
        expect("unsavepost", MEMBER, POST);
        expect("saved", MEMBER, GET);
        expect("editcomment", MEMBER, GET);
        expect("updatecomment", MEMBER, POST);
        expect("writepost", WRITER, GET);
        expect("sendpost", WRITER, POST);
        expect("editpost", WRITER, GET);
        expect("updatepost", WRITER, POST);
        expect("deletepost", WRITER, GET, POST);
        expect("adminusers", ADMIN, GET);
        expect("changerole", ADMIN, POST);
        expect("resetpassword", ADMIN, POST);
        expect("deleteuser", ADMIN, POST);
        expect("admincategories", ADMIN, GET);
        expect("createcategory", ADMIN, POST);
        expect("renamecategory", ADMIN, POST);
        expect("deletecategory", ADMIN, POST);
        expect("admintags", ADMIN, GET);
        expect("renametag", ADMIN, POST);
        expect("deletetag", ADMIN, POST);
        expect("mergetag", ADMIN, POST);
        expect("pinpost", ADMIN, POST);
        expect("unpinpost", ADMIN, POST);
        expect("admincomments", ADMIN, GET);
        expect("approvecomment", ADMIN, POST);
        expect("deletewaitingcomment", ADMIN, POST);
        expect("writerrequest", MEMBER, GET);
        expect("sendwriterrequest", MEMBER, POST);
        expect("adminwriterrequests", ADMIN, GET);
        expect("approvewriterrequest", ADMIN, POST);
        expect("declinewriterrequest", ADMIN, POST);
    }

    /** The admin area: every action in it is for admins only */
    private static final List<String> ADMIN_ACTIONS = Arrays.asList("adminusers", "changerole", "resetpassword", "deleteuser",
            "admincategories", "createcategory", "renamecategory", "deletecategory",
            "admintags", "renametag", "deletetag", "mergetag", "pinpost", "unpinpost",
            "admincomments", "approvecomment", "deletewaitingcomment",
            "adminwriterrequests", "approvewriterrequest", "declinewriterrequest");

    private static final class Expected {
        final Access access;
        final Set<String> methods;

        Expected(Access access, String... methods) {
            this.access = access;
            this.methods = new HashSet<>(Arrays.asList(methods));
        }
    }

    private static void expect(String name, Access access, String... methods) {
        TABLE.put(name, new Expected(access, methods));
    }

    private static final SessionUser USER = new SessionUser(6, "Andrey2008", "user");
    private static final SessionUser WRITER_USER = new SessionUser(2, "writer", "writer");
    private static final SessionUser ADMIN_USER = new SessionUser(1, "admin", "admin");

    /** A pool that fails the test if anything borrows from it */
    private static ConnectionPool unusedPool() {
        return (ConnectionPool) Proxy.newProxyInstance(CompositionRootTest.class.getClassLoader(),
                new Class<?>[] { ConnectionPool.class }, (proxy, method, args) -> {
                    if ("toString".equals(method.getName())) {
                        return "unusedPool";
                    }
                    throw new AssertionError("building the application must not use the pool: " + method.getName());
                });
    }

    /** A request whose only supported call is getParameter("action") */
    private static HttpServletRequest requestWithAction(String action) {
        return (HttpServletRequest) Proxy.newProxyInstance(CompositionRootTest.class.getClassLoader(),
                new Class<?>[] { HttpServletRequest.class }, (proxy, method, args) -> {
                    if ("getParameter".equals(method.getName()) && "action".equals(args[0])) {
                        return action;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private final ActionFactory factory = CompositionRoot.buildActionFactory(unusedPool());

    @Test
    void testBuildsWithoutTouchingTheDatabaseAndRegistersEveryActionTheViewsUse() {
        assertTrue(this.factory.getAction(requestWithAction(null)).isPresent());
        for (String action : VIEW_ACTIONS) {
            assertTrue(this.factory.getAction(requestWithAction(action)).isPresent(), action);
        }
        // the old name of the settings page, never registered
        assertFalse(this.factory.getAction(requestWithAction("changeSettings")).isPresent());
    }

    /** One readable address of every page the router knows (routing.Routes) */
    private static final String[] READABLE_PATHS = { "/", "/post/a", "/category/a", "/tag/a", "/author/a",
            "/author/a/posts", "/author/a/comments", "/archive/2022/01", "/tags", "/about", "/search", "/feed.xml",
            "/sitemap.xml", "/robots.txt" };

    @Test
    void testEveryReadableAddressLeadsToARegisteredActionThatAnyoneMayRead() {
        for (String path : READABLE_PATHS) {
            String action = Routes.resolve(path).get().getAction();
            RegisteredAction registered = this.factory.getAction(requestWithAction(action)).orElse(null);
            assertTrue(registered != null, path + " -> " + action);
            assertEquals(ANYONE, registered.getRule().getAccess(), path);
            assertTrue(registered.getRule().allowsMethod(GET), path);
            assertFalse(registered.getRule().allowsMethod(POST), path);
        }
    }

    @Test
    void testEveryRegisteredActionHasTheRuleOfTheAccessTable() {
        assertEquals(TABLE.keySet(), this.factory.getActionNames());
        for (Map.Entry<String, Expected> entry : TABLE.entrySet()) {
            AccessRule rule = this.factory.getAction(requestWithAction(entry.getKey())).get().getRule();
            assertEquals(entry.getValue().access, rule.getAccess(), entry.getKey());
            assertEquals(entry.getValue().methods, rule.getMethods(), entry.getKey());
        }
    }

    private Verdict verdict(String name, String method, SessionUser user) {
        FakeHttpSession session = new FakeHttpSession();
        if (user != null) {
            session.with(SessionUser.ATTRIBUTE, user);
        }
        RegisteredAction action = this.factory.getAction(requestWithAction(name)).get();
        // with the session's CSRF token, as the application's forms send it
        FakeHttpServletRequest request = new FakeHttpServletRequest(method).session(session)
                .param(CsrfToken.PARAMETER, CsrfToken.of(session.proxy()));
        return AccessControl.check(action.getRule(), request.proxy());
    }

    @Test
    void testAnonymousUserWriterAndAdminGetTheRightOutcomeForEveryAction() {
        for (Map.Entry<String, Expected> entry : TABLE.entrySet()) {
            String name = entry.getKey();
            Access access = entry.getValue().access;
            for (String method : entry.getValue().methods) {
                String where = name + " " + method;
                assertEquals(access == ANYONE ? Verdict.ALLOW : Verdict.LOG_IN, verdict(name, method, null), where);
                assertEquals(access == WRITER || access == ADMIN ? Verdict.FORBIDDEN : Verdict.ALLOW,
                        verdict(name, method, USER), where);
                assertEquals(access == ADMIN ? Verdict.FORBIDDEN : Verdict.ALLOW, verdict(name, method, WRITER_USER),
                        where);
                assertEquals(Verdict.ALLOW, verdict(name, method, ADMIN_USER), where);
            }
        }
    }

    @Test
    void testEveryAdminActionIsForbiddenToUsersAndWritersAndSendsAnonymousVisitorsToLogIn() {
        assertEquals(new HashSet<>(ADMIN_ACTIONS), TABLE.entrySet().stream().filter(e -> e.getValue().access == ADMIN)
                .map(Map.Entry::getKey).collect(Collectors.toSet()), "the admin actions are the ADMIN rows of the table");
        for (String name : ADMIN_ACTIONS) {
            for (String method : TABLE.get(name).methods) {
                assertEquals(Verdict.FORBIDDEN, verdict(name, method, USER), name + " " + method);
                assertEquals(Verdict.FORBIDDEN, verdict(name, method, WRITER_USER), name + " " + method);
                assertEquals(Verdict.LOG_IN, verdict(name, method, null), name + " " + method);
                assertEquals(Verdict.ALLOW, verdict(name, method, ADMIN_USER), name + " " + method);
            }
        }
    }

    @Test
    void testEveryActionRefusesTheMethodsItDoesNotAccept() {
        for (Map.Entry<String, Expected> entry : TABLE.entrySet()) {
            for (String method : Arrays.asList(GET, POST, "PUT", "DELETE")) {
                if (!entry.getValue().methods.contains(method)) {
                    assertEquals(Verdict.WRONG_METHOD, verdict(entry.getKey(), method, ADMIN_USER),
                            entry.getKey() + " " + method);
                }
            }
        }
    }

    @Test
    void testEveryPostIsRefusedWithoutTheToken() {
        for (Map.Entry<String, Expected> entry : TABLE.entrySet()) {
            if (entry.getValue().methods.contains(POST)) {
                FakeHttpSession session = new FakeHttpSession().with(SessionUser.ATTRIBUTE, ADMIN_USER);
                CsrfToken.of(session.proxy());
                RegisteredAction action = this.factory.getAction(requestWithAction(entry.getKey())).get();
                assertEquals(Verdict.BAD_TOKEN,
                        AccessControl.check(action.getRule(), FakeHttpServletRequest.post().session(session).proxy()),
                        entry.getKey());
            }
        }
    }

    @Test
    void testEveryActionThatChangesStateAcceptsOnlyPost() {
        for (String name : Arrays.asList("logout", "sendcomment", "sendpost", "deletecomment", "updatepost",
                "updateprofile", "updateaccount", "changepassword", "changerole", "resetpassword", "deleteuser",
                "createcategory", "renamecategory", "deletecategory", "renametag", "deletetag", "mergetag")) {
            assertEquals(new HashSet<>(Arrays.asList(POST)), TABLE.get(name.toLowerCase(Locale.ROOT)).methods, name);
        }
    }

    @Test
    void testTheApplicationCarriesTheSessionStoreWithTheIdleTimeoutTomcatHad() {
        Application application = CompositionRoot.build(unusedPool());

        assertEquals(Duration.ofMinutes(30), application.getSessionService().idleTimeout());
        assertTrue(application.getSessionService().isToken(application.getSessionService().newToken()));
    }

    @Test
    void testTheApplicationCarriesTheReadinessCheckWithoutAskingThePoolYet() {
        assertNotNull(CompositionRoot.build(unusedPool()).getDatabaseReadiness());
    }

}
