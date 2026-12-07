package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;

class PageMetaTest {

    @Test
    void testTheDescriptionIsThePlainTextOnOneLine() {
        assertEquals("Pools A pool lends connections and takes them back.",
                PageMeta.description("# Pools\n\nA *pool* lends [connections](https://example.com)\nand takes them back."));
    }

    @Test
    void testALongDescriptionIsCutWithAnEllipsis() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            text.append("word ");
        }
        String description = PageMeta.description(text.toString());
        assertEquals(PageMeta.DESCRIPTION_LENGTH, description.length());
        assertTrue(description.endsWith("..."), description);
    }

    @Test
    void testAPostWithoutTextHasAnEmptyDescription() {
        assertEquals("", PageMeta.description(null));
        assertEquals("", PageMeta.description("  \n\n "));
    }

    /** Escaping is the view's (c:out); the value keeps the characters as typed */
    @Test
    void testTheDescriptionKeepsMarkupCharactersForTheViewToEscape() {
        assertEquals("<script>\"quoted\" & 'single'", PageMeta.description("<script>\"quoted\" & 'single'"));
    }

    @Test
    void testTheCanonicalAddressIsTheAbsoluteAddressAskedFor() {
        HttpServletRequest forwarded = FakeHttpServletRequest.get().server("https", "blog.example.com", 443).proxy();
        forwarded.setAttribute(RequestDispatcher.FORWARD_REQUEST_URI, "/blog/controller");
        forwarded.setAttribute(RequestDispatcher.FORWARD_QUERY_STRING, "action=relatedPost&category=develop");
        assertEquals("https://blog.example.com/blog/controller?action=relatedPost&category=develop",
                PageMeta.canonical(forwarded));
        assertEquals("http://localhost:8080/journal/controller?action=tags", PageMeta.canonical(
                FakeHttpServletRequest.get().contextPath("/journal").param("action", "tags").proxy()));
    }

    @Test
    void testAFormsAnswerAndAnErrorPageHaveNoCanonicalAddress() {
        assertNull(PageMeta.canonical(FakeHttpServletRequest.post().param("action", "login").proxy()));
        HttpServletRequest error = FakeHttpServletRequest.get().proxy();
        error.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/blog/nothing");
        assertNull(PageMeta.canonical(error));
    }

    @Test
    void testAPostHasOneAddressWithItsSlugEncoded() {
        assertEquals("/controller?action=postDetail&postSlug=pools", PageMeta.postPath("pools"));
        assertEquals("/controller?action=postDetail&postSlug=a%26b%3Dc+d", PageMeta.postPath("a&b=c d"));
        assertEquals("http://localhost:8080/blog/controller?action=postDetail&postSlug=pools",
                PageMeta.absolute(FakeHttpServletRequest.get().proxy(), PageMeta.postPath("pools")));
    }

    @Test
    void testDatesAreIso8601InUtcToTheSecond() {
        assertEquals("2021-12-29T19:11:00Z", PageMeta.isoTime(Timestamp.from(Instant.parse("2021-12-29T19:11:00.700Z"))));
        assertEquals("", PageMeta.isoTime(null));
    }

    @Test
    void testTheLocaleFollowsThePageLanguage() {
        assertEquals("ru_RU", PageMeta.ogLocale("ru"));
        assertEquals("en_US", PageMeta.ogLocale("en"));
        assertEquals("en_US", PageMeta.ogLocale(null));
    }
}
