package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.security.Access;
import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.AccessRule;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.service.impl.TagServiceImpl;
import by.bsuir.blog.view.AboutText;
import by.bsuir.blog.view.NavigationMenu;
import by.bsuir.blog.view.ViewSession;

/**
 * An anonymous reader's GET of a reading page opens no session, so the response carries no session
 * cookie: neither the access check, the navbar's categories, the action nor what the views read
 * ({@link ViewSession}) creates one. The views themselves are compiled with session="false"
 * ({@code ViewStructureTest}); the whole response was checked with curl on Tomcat.
 */
class AnonymousReadingTest {

    private final ActionFixture blog = new ActionFixture();

    AnonymousReadingTest() {
        this.blog.comment(this.blog.post("pools", this.blog.anna), this.blog.carl, "Nice");
    }

    /** Each reading action with the parameters of one of its pages */
    private Map<Action, String[]> readingPages() {
        Map<Action, String[]> pages = new LinkedHashMap<>();
        pages.put(new DefaultAction(this.blog.postService, this.blog.sidebar), new String[] {});
        pages.put(new PostDetailAction(this.blog.postService, this.blog.reactionService, this.blog.sidebar), new String[] { Action.SLUG_PARAM, "pools" });
        RelatedPostAction related = new RelatedPostAction(this.blog.postService, this.blog.categoryService,
                new TagServiceImpl(this.blog.tags, new FakeTransactions()), this.blog.sidebar);
        pages.put(related, new String[] { "category", "java" });
        pages.put(new SearchAction(this.blog.postService), new String[] { "q", "pools" });
        pages.put(new ArchiveAction(this.blog.postService, this.blog.sidebar),
                new String[] { Action.YEAR_PARAM, "2026", Action.MONTH_PARAM, "1" });
        pages.put(new TagIndexAction(this.blog.postService, this.blog.sidebar), new String[] {});
        pages.put(new RssAction(this.blog.postService), new String[] {});
        pages.put(new AboutAction(AboutText.fromClassPath(), this.blog.sidebar), new String[] {});
        pages.put(new UserProfileAction(this.blog.userService(), this.blog.postService),
                new String[] { Action.USER_LOGIN, "anna" });
        pages.put(new UserPostAction(this.blog.postService, this.blog.userService()),
                new String[] { Action.USER_LOGIN, "anna" });
        pages.put(new UserCommentAction(this.blog.postService, this.blog.userService()),
                new String[] { Action.USER_LOGIN, "carl" });
        return pages;
    }

    @Test
    void testAReadingPageOpensNoSession() throws Exception {
        NavigationMenu menu = new NavigationMenu(this.blog.categoryService);
        // also a list filtered by the posts' language (S9), which is a query parameter, not a session's
        for (String filter : new String[] { null, "ru" })
        for (Map.Entry<Action, String[]> page : readingPages().entrySet()) {
            FakeHttpServletRequest request = FakeHttpServletRequest.get();
            String[] params = page.getValue();
            for (int i = 0; i < params.length; i += 2) {
                request.param(params[i], params[i + 1]);
            }
            if (filter != null) {
                request.param(Action.LANGUAGE_FILTER, filter);
            }
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            String name = page.getKey().getClass().getSimpleName() + (filter == null ? "" : " lang=" + filter);

            // what the controller does, in its order, and what base.jspf reads
            menu.addTo(request.proxy());
            assertEquals(AccessControl.Verdict.ALLOW, AccessControl.check(AccessRule.get(Access.ANYONE), request.proxy()), name);
            page.getKey().execute(request.proxy(), response.proxy());
            assertEquals("en", ViewSession.language(request.proxy()), name);
            assertNull(ViewSession.account(request.proxy()), name);

            assertEquals(200, response.status(), name);
            assertNull(request.session(), name + " opened a session");
        }
    }

    @Test
    void testTheLogInPageOpensOneForItsFormsToken() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        // what csrfField.jspf calls on a page with a POST form
        CsrfToken.of(request.proxy());

        assertTrue(request.session() != null);
    }

}
