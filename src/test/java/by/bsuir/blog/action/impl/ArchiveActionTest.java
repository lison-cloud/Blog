package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.MonthCount;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.Sidebar;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.view.SidebarContent;

class ArchiveActionTest {

    private static final ActionResult LIST = ActionResult.forward("/WEB-INF/pages/main.jsp");
    private static final ActionResult NOT_FOUND = ActionResult.forward("/WEB-INF/pages/notFound.jsp");

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new ArchiveAction(this.blog.postService, this.blog.sidebar);

    ArchiveActionTest() {
        // ActionFixture.post publishes on 2026-01-01 10:00 UTC
        this.blog.post("january", this.blog.anna);
        PostEntity lastDay = this.blog.post("last-second", this.blog.boris);
        lastDay.setPublishedAt(Timestamp.valueOf("2026-01-31 23:59:59"));
        PostEntity february = this.blog.post("february", this.blog.anna);
        february.setPublishedAt(Timestamp.valueOf("2026-02-01 00:00:00"));
        // hidden in January: a draft (no publication date) and a post scheduled in July
        this.blog.draft("secret", this.blog.anna);
        this.blog.scheduled("later", this.blog.anna);
    }

    private FakeHttpServletRequest archive(String year, String month) {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "archive");
        if (year != null) {
            request.param(Action.YEAR_PARAM, year);
        }
        if (month != null) {
            request.param(Action.MONTH_PARAM, month);
        }
        return request;
    }

    @SuppressWarnings("unchecked")
    private static List<String> slugs(FakeHttpServletRequest request) {
        return ((List<Post>) request.attribute("posts")).stream().map(Post::getSlug).collect(Collectors.toList());
    }

    private void assertNotFound(FakeHttpServletRequest request) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        assertEquals(NOT_FOUND, this.action.execute(request.proxy(), response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
    }

    @Test
    void testAMonthListsItsVisiblePostsNewestFirst() throws Exception {
        FakeHttpServletRequest request = archive("2026", "1");

        assertEquals(LIST, this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy()));

        assertEquals(Arrays.asList("last-second", "january"), slugs(request));
        assertEquals(2026, request.attribute("archiveYear"));
        assertEquals(1, request.attribute("archiveMonth"));
        assertEquals(1, ((Page<?>) request.attribute("postPage")).getNumber());
    }

    @Test
    void testTheMonthStartsAtItsFirstSecondUtc() throws Exception {
        FakeHttpServletRequest request = archive("2026", "02");

        this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy());

        assertEquals(Arrays.asList("february"), slugs(request));
    }

    @Test
    void testAMonthWithOnlyHiddenPostsIsNotFound() throws Exception {
        // "later" is scheduled for July 2026
        assertNotFound(archive("2026", "7"));
        assertNotFound(archive("2025", "12"));
    }

    @Test
    void testMissingMalformedAndOutOfRangeMonthsAreNotFound() throws Exception {
        for (String[] month : new String[][] { { null, "1" }, { "2026", null }, { "", "" }, { "abc", "1" },
                { "2026", "x" }, { "2026", "0" }, { "2026", "13" }, { "2026", "-1" }, { "999", "1" },
                { "10000", "1" }, { "2026.5", "1" }, { "99999999999", "1" } }) {
            assertNotFound(archive(month[0], month[1]));
        }
    }

    @Test
    void testAPageAfterTheLastIsNotFound() throws Exception {
        assertNotFound(archive("2026", "1").param(Action.PAGE_PARAM, "2"));
        assertNotFound(archive("2026", "1").param(Action.PAGE_PARAM, "0"));
    }

    @Test
    void testTheMonthIsMarkedInTheSidebar() throws Exception {
        FakeHttpServletRequest request = archive("2026", "1");

        this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy());

        Sidebar sidebar = (Sidebar) request.attribute(SidebarContent.ATTRIBUTE);
        // February 2026 and January 2026; July (the scheduled post) is not there yet
        assertEquals(Arrays.asList(2, 1), sidebar.getMonths().stream().map(MonthCount::getMonth)
                .collect(Collectors.toList()));
        assertEquals(2, sidebar.getMonths().get(1).getPosts());
    }


    @Test
    void testAMonthFilteredByLanguageListsOnlyItsPostsAndIsShownEvenWhenEmpty() throws Exception {
        this.blog.posts.getBySlug("january").get().setLanguage("ru");
        FakeHttpServletRequest russian = archive("2026", "1").param(Action.LANGUAGE_FILTER, "ru");
        FakeHttpServletRequest empty = archive("2026", "2").param(Action.LANGUAGE_FILTER, "ru");

        assertEquals(LIST, this.action.execute(russian.proxy(), new FakeHttpServletResponse().proxy()));
        assertEquals(Arrays.asList("january"), slugs(russian));
        assertEquals("ru", russian.attribute("languageFilter"));
        // the filter's links never lead to an error page: a month with posts, none in Russian
        assertEquals(LIST, this.action.execute(empty.proxy(), new FakeHttpServletResponse().proxy()));
        assertEquals(Arrays.asList(), slugs(empty));
        // a month without visible posts stays 404, filtered or not
        assertNotFound(archive("2025", "12").param(Action.LANGUAGE_FILTER, "ru").param(Action.PAGE_PARAM, "2"));
    }
}
