package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.Sidebar;
import by.bsuir.blog.view.SidebarContent;

class DefaultActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new DefaultAction(this.blog.postService, this.blog.sidebar);

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    DefaultActionTest() {
        for (int i = 1; i <= Page.SIZE + 2; i++) {
            this.blog.post("p" + i, this.blog.anna);
        }
        this.blog.draft("secret", this.blog.anna);
    }

    private FakeHttpServletRequest feed(String page) {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "latestPost");
        return page == null ? request : request.param(Action.PAGE_PARAM, page);
    }

    @SuppressWarnings("unchecked")
    private static List<String> slugs(FakeHttpServletRequest request) {
        return ((List<Post>) request.attribute("posts")).stream().map(Post::getSlug).collect(Collectors.toList());
    }

    @Test
    void testWithoutAPageNumberShowsTheFirstPage() throws Exception {
        FakeHttpServletRequest request = feed(null);

        assertEquals(ActionResult.forward("/WEB-INF/pages/main.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals(Page.SIZE, slugs(request).size());
        assertEquals(1, ((Page<?>) request.attribute("postPage")).getNumber());
    }

    @Test
    void testShowsTheRequestedPageWithoutDrafts() throws Exception {
        FakeHttpServletRequest request = feed(" 2 ");

        assertEquals(ActionResult.forward("/WEB-INF/pages/main.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        // the fixture's posts share one date, so the higher id comes first
        assertEquals(java.util.Arrays.asList("p2", "p1"), slugs(request));
        assertEquals(2, ((Page<?>) request.attribute("postPage")).getNumber());
    }

    @Test
    void testAPageThatDoesNotExistIsNotFound() throws Exception {
        for (String page : new String[] { "3", "0", "-1", "abc", "1.5", "99999999999" }) {
            FakeHttpServletRequest request = feed(page);
            FakeHttpServletResponse response = new FakeHttpServletResponse();

            assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), this.action.execute(request.proxy(), response.proxy()), page);
            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status(), page);
            assertNull(request.attribute("posts"), page);
        }
    }

    @Test
    void testAnEmptyPageParameterIsTheFirstPage() throws Exception {
        assertEquals(1, Action.pageParameter(feed("").proxy()));
        assertEquals(1, Action.pageParameter(feed(null).proxy()));
        assertEquals(7, Action.pageParameter(feed("7").proxy()));
        assertEquals(0, Action.pageParameter(feed("0").proxy()));
    }

    @Test
    void testTheFeedListsThePinnedPostsFirstAndMarksThem() throws Exception {
        this.blog.posts.getBySlug("p3").get().setPinned(true);
        // a pinned draft stays hidden
        this.blog.posts.getBySlug("secret").get().setPinned(true);
        FakeHttpServletRequest request = feed(null);

        this.action.execute(request.proxy(), this.response.proxy());

        List<String> first = slugs(request);
        assertEquals("p3", first.get(0));
        assertEquals("p12", first.get(1));
        assertFalse(first.contains("secret"));
        assertEquals(Boolean.TRUE, request.attribute("pinnedFirst"));
        // every post once: the second page goes on where the first stopped, without p3
        FakeHttpServletRequest second = feed("2");
        this.action.execute(second.proxy(), this.response.proxy());
        assertEquals(java.util.Arrays.asList("p2", "p1"), slugs(second));
    }


    @Test
    void testTheFeedHasTheSidebar() throws Exception {
        FakeHttpServletRequest request = feed(null);

        this.action.execute(request.proxy(), this.response.proxy());

        Sidebar sidebar = (Sidebar) request.attribute(SidebarContent.ATTRIBUTE);
        // the fixture's twelve published posts, all in java in January 2026; the draft is not counted
        assertEquals(1, sidebar.getCategories().size());
        assertEquals(12, sidebar.getCategories().get(0).getPosts());
        assertEquals(1, sidebar.getMonths().size());
        assertEquals(12, sidebar.getMonths().get(0).getPosts());
    }

    @Test
    void testAPageThatDoesNotExistHasNoSidebar() throws Exception {
        FakeHttpServletRequest request = feed("9");

        this.action.execute(request.proxy(), this.response.proxy());

        assertNull(request.attribute(SidebarContent.ATTRIBUTE));
    }


    @Test
    void testTheFeedCanBeLimitedToOneLanguageAndSaysWhichToItsFilter() throws Exception {
        this.blog.posts.getBySlug("p3").get().setLanguage("ru");
        FakeHttpServletRequest russian = feed(null).param(Action.LANGUAGE_FILTER, "ru");
        FakeHttpServletRequest every = feed(null).param(Action.LANGUAGE_FILTER, "xx");

        this.action.execute(russian.proxy(), this.response.proxy());
        this.action.execute(every.proxy(), this.response.proxy());

        assertEquals(Arrays.asList("p3"), slugs(russian));
        assertEquals("ru", russian.attribute("languageFilter"));
        assertEquals(Page.SIZE, slugs(every).size());
        assertNull(every.attribute("languageFilter"), "an unknown value filters nothing");
    }
}
