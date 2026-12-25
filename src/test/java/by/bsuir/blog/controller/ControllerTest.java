package by.bsuir.blog.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.action.RegisteredAction;
import by.bsuir.blog.action.impl.ActionFactoryImpl;
import by.bsuir.blog.security.Access;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.impl.CategoryServiceImpl;
import by.bsuir.blog.view.NavigationMenu;

class ControllerTest {

    private int runs;

    private final Controller controller;

    ControllerTest() {
        Action action = (request, response) -> {
            this.runs++;
            return ActionResult.forward("/WEB-INF/pages/page.jsp");
        };
        Map<String, RegisteredAction> actions = new HashMap<>();
        actions.put("page", new RegisteredAction(AccessRule.get(Access.ANYONE), action));
        actions.put("write", new RegisteredAction(AccessRule.get(Access.WRITER), action));
        actions.put("change", new RegisteredAction(AccessRule.post(Access.MEMBER), action));
        actions.put("form", new RegisteredAction(AccessRule.getAndPost(Access.ANYONE), action));
        actions.put("written", new RegisteredAction(AccessRule.get(Access.ANYONE), (request, response) -> {
            this.runs++;
            return ActionResult.written();
        }));
        actions.put("saved", new RegisteredAction(AccessRule.get(Access.ANYONE), (request, response) -> {
            this.runs++;
            return ActionResult.redirect("/controller?action=page&postSlug=a%20b");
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

    /**
     * The page of an action that accepts POST shows a POST form, whose CSRF field needs a session; it
     * is made before the page renders, as a session made later could not send its cookie once the
     * page had written more than the response buffer
     */
    @Test
    void testThePageOfAnActionThatAcceptsPostGetsItsSessionAndTokenBeforeItRenders() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "form");

        run(request);

        assertEquals("/WEB-INF/pages/page.jsp", request.forwardedTo());
        assertNotNull(request.session(), "no session before the page");
        // "csrf", the session attribute CsrfToken keeps the token in
        String token = (String) request.session().proxy().getAttribute("csrf");
        assertNotNull(token, "no CSRF token before the page");
        // the page's field shows the same token
        assertEquals(token, CsrfToken.of(request.proxy()));
    }

    @Test
    void testAPageOfAnActionThatOnlyShowsSomethingOpensNoSession() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "page");

        run(request);

        assertEquals("/WEB-INF/pages/page.jsp", request.forwardedTo());
        assertNull(request.session());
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
    void testARedirectGoesToThePathUnderTheRequestsContextPath() throws Exception {
        FakeHttpServletResponse atBlog = run(FakeHttpServletRequest.get().param("action", "saved"));
        FakeHttpServletResponse atOther = run(FakeHttpServletRequest.get().param("action", "saved")
                .contextPath("/journal"));
        FakeHttpServletResponse atRoot = run(FakeHttpServletRequest.get().param("action", "saved").contextPath(""));

        assertEquals("/blog/controller?action=page&postSlug=a%20b", atBlog.redirectedTo());
        assertEquals("/journal/controller?action=page&postSlug=a%20b", atOther.redirectedTo());
        assertEquals("/controller?action=page&postSlug=a%20b", atRoot.redirectedTo());
    }

    @Test
    void testAnonymousGetUnderAnotherContextPathIsSentToItsLogInAndRemembered() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "write").contextPath("/journal");

        FakeHttpServletResponse response = run(request);

        assertEquals("/journal/controller?action=login", response.redirectedTo());
        assertEquals("/controller?action=write", request.session().attribute(AccessControl.TARGET_ATTRIBUTE));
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
        // the page as a path inside the application, which the log-in redirects to
        assertEquals("/controller?action=write", request.session().attribute(AccessControl.TARGET_ATTRIBUTE));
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

    /** A user service whose only account is user 3, "someone", with this role and an empty password stamp */
    private static UserService accounts(String[] role) {
        return (UserService) Proxy.newProxyInstance(ControllerTest.class.getClassLoader(),
                new Class<?>[] { UserService.class }, (proxy, method, args) -> {
                    if ("getAccount".equals(method.getName())) {
                        if (role[0] == null) {
                            throw new UserServiceException("database down");
                        }
                        return (long) args[0] == 3 ? Optional.of(new Account(3, "someone", role[0], ""))
                                : Optional.empty();
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void testARoleChangedInTheDatabaseDecidesTheAccessOfTheNextRequest() throws Exception {
        String[] role = { "user" };
        Controller checked = new Controller(this.controller.factory(), new AccountCheck(accounts(role)));
        // the session still says writer, as it did at log-in
        FakeHttpSession session = loggedIn("writer");

        FakeHttpServletResponse demoted = new FakeHttpServletResponse();
        checked.service(FakeHttpServletRequest.get().param("action", "write").session(session).proxy(),
                demoted.proxy());
        assertEquals(HttpServletResponse.SC_FORBIDDEN, demoted.status());
        assertEquals(0, this.runs);

        role[0] = "writer";
        FakeHttpServletRequest promoted = FakeHttpServletRequest.get().param("action", "write").session(session);
        checked.service(promoted.proxy(), new FakeHttpServletResponse().proxy());
        assertEquals(1, this.runs);
        assertEquals("/WEB-INF/pages/page.jsp", promoted.forwardedTo());
    }

    @Test
    void testADeletedAccountMakesTheRequestAnonymous() throws Exception {
        Controller checked = new Controller(this.controller.factory(), new AccountCheck(accounts(new String[] { "user" })));
        FakeHttpSession session = new FakeHttpSession().with(SessionUser.ATTRIBUTE, new SessionUser(4, "gone", "writer"));
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        checked.service(FakeHttpServletRequest.get().param("action", "write").session(session).proxy(),
                response.proxy());

        assertTrue(session.isInvalidated());
        assertEquals("/blog/controller?action=login", response.redirectedTo());
        assertEquals(0, this.runs);
    }

    @Test
    void testAnAccountThatCannotBeReadIsTheErrorPage() throws Exception {
        Controller checked = new Controller(this.controller.factory(), new AccountCheck(accounts(new String[] { null })));
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        checked.service(FakeHttpServletRequest.get().param("action", "page").session(loggedIn("writer")).proxy(),
                response.proxy());

        assertEquals(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, response.status());
        assertEquals(0, this.runs);
    }

    @Test
    void testEveryRequestGetsTheNavbarsCategoriesAlsoAnUnknownAction() throws Exception {
        FakeCategoryRepository categories = new FakeCategoryRepository();
        Category java = new Category();
        java.setTitleEn("Java");
        java.setTitleRu("Джава");
        java.setSlug("java");
        categories.insert(java);
        Controller withMenu = new Controller(this.controller.factory(), null,
                new NavigationMenu(new CategoryServiceImpl(categories, Clock.systemUTC())));

        FakeHttpServletRequest page = FakeHttpServletRequest.get().param("action", "page");
        withMenu.service(page.proxy(), new FakeHttpServletResponse().proxy());
        FakeHttpServletRequest unknown = FakeHttpServletRequest.get().param("action", "nothing");
        withMenu.service(unknown.proxy(), new FakeHttpServletResponse().proxy());

        assertEquals(Arrays.asList(java), page.attribute(NavigationMenu.CATEGORIES));
        assertEquals(Arrays.asList(java), unknown.attribute(NavigationMenu.CATEGORIES));
        assertEquals(1, categories.getAllQueries, "the second request uses the cache");
    }


    /** The answer to a GET of this old address of a reading page, given as its parameters */
    private FakeHttpServletResponse old(String... namesAndValues) throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            request.param(namesAndValues[i], namesAndValues[i + 1]);
        }
        return run(request);
    }

    private static void assertMovedTo(String location, FakeHttpServletResponse response) {
        assertEquals(HttpServletResponse.SC_MOVED_PERMANENTLY, response.status(), location);
        assertEquals(location, response.header("Location"));
    }

    @Test
    void testOldAddressesOfReadingPagesMovePermanentlyToTheirReadableOnes() throws Exception {
        assertMovedTo("/blog/", old());
        assertMovedTo("/blog/?page=2", old("action", "latestPost", "page", "2"));
        assertMovedTo("/blog/post/%D0%BF%D1%83%D0%BB", old("action", "postDetail", "postSlug", "пул"));
        assertMovedTo("/blog/category/develop", old("action", "relatedPost", "category", "develop"));
        assertMovedTo("/blog/tag/Big%20Data?page=2", old("action", "relatedPost", "tag", "Big Data", "page", "2"));
        assertMovedTo("/blog/tag/C%2B%2B", old("action", "relatedPost", "tag", "C++"));
        assertMovedTo("/blog/author/writer", old("action", "userProfile", "userLogin", "writer"));
        assertMovedTo("/blog/author/writer/posts", old("action", "userPost", "userLogin", "writer"));
        assertMovedTo("/blog/author/writer/comments", old("action", "userComment", "userLogin", "writer"));
        assertMovedTo("/blog/archive/2022/01", old("action", "archive", "year", "2022", "month", "1"));
        assertMovedTo("/blog/tags", old("action", "tags"));
        assertMovedTo("/blog/about", old("action", "About"));
        assertMovedTo("/blog/search?q=java+8", old("action", "search", "q", "java 8"));
        assertMovedTo("/blog/feed.xml", old("action", "rss"));
        assertEquals(0, this.runs, "an old address runs no action");
    }

    @Test
    void testTheRedirectFollowsTheContextPath() throws Exception {
        FakeHttpServletResponse journal = run(FakeHttpServletRequest.get().param("action", "tags").contextPath("/journal"));
        FakeHttpServletResponse root = run(FakeHttpServletRequest.get().param("action", "tags").contextPath(""));

        assertMovedTo("/journal/tags", journal);
        assertMovedTo("/tags", root);
    }

    @Test
    void testOtherRequestsAreNotRedirected() throws Exception {
        // a request the router forwarded is at its readable address already
        FakeHttpServletResponse forwarded = run(FakeHttpServletRequest.get().param("action", "page")
                .dispatcherType(jakarta.servlet.DispatcherType.FORWARD));
        assertEquals(HttpServletResponse.SC_OK, forwarded.status());
        FakeHttpServletResponse routedTags = run(FakeHttpServletRequest.get().param("action", "tags")
                .dispatcherType(jakarta.servlet.DispatcherType.FORWARD));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, routedTags.status(), "not registered here, so 404, not 301");
        // a POST, a page without a readable address, and parameters that cannot be one
        assertEquals(HttpServletResponse.SC_NOT_FOUND, run(FakeHttpServletRequest.post().param("action", "tags")).status());
        assertEquals(HttpServletResponse.SC_OK, run(FakeHttpServletRequest.get().param("action", "page")).status());
        assertEquals(HttpServletResponse.SC_NOT_FOUND,
                old("action", "postDetail", "postSlug", "a/b").status());
        assertEquals(HttpServletResponse.SC_NOT_FOUND, old("action", "relatedPost", "category", "a", "tag", "b").status());
    }
}
