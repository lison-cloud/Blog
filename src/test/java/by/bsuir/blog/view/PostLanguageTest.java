package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;

class PostLanguageTest {

    @Test
    void testAPostInTheOtherLanguageIsMarked() {
        assertEquals(" lang=\"ru\"", PostLanguage.langAttribute("ru", "en"));
        assertEquals(" lang=\"en\"", PostLanguage.langAttribute("en", "ru"));
    }

    @Test
    void testAPostInThePagesLanguageIsNotMarked() {
        assertEquals("", PostLanguage.langAttribute("en", "en"));
        assertEquals("", PostLanguage.langAttribute("ru", "ru"));
    }

    @Test
    void testOnlyAPostLanguageIsEverWritten() {
        // whatever a row might hold, nothing but en or ru reaches the markup
        assertEquals("", PostLanguage.langAttribute(null, "en"));
        assertEquals("", PostLanguage.langAttribute("\"><", "en"));
        assertEquals("", PostLanguage.langAttribute("de", "en"));
    }

    @Test
    void testTheFilterLinksGoToTheFirstPageOfTheSameListInOneOrEveryLanguage() {
        FakeHttpServletRequest category = FakeHttpServletRequest.get().param("action", "relatedPost")
                .param("category", "develop").param("page", "3");

        assertEquals("/blog/category/develop?lang=ru", PostLanguage.filterUrl(category.proxy(), "ru"));
        assertEquals("/blog/category/develop?lang=en", PostLanguage.filterUrl(category.proxy(), "en"));
        assertEquals("/blog/category/develop", PostLanguage.filterUrl(category.proxy(), ""));
        FakeHttpServletRequest filtered = FakeHttpServletRequest.get().param("action", "latestPost").param("lang", "ru")
                .param("page", "2");
        assertEquals("/blog/", PostLanguage.filterUrl(filtered.proxy(), ""));
        assertEquals("/blog/?lang=en", PostLanguage.filterUrl(filtered.proxy(), "en"));
        assertEquals("/journal/?lang=en", PostLanguage.filterUrl(filtered.contextPath("/journal").proxy(), "en"));
    }

    @Test
    void testTheFilterLinksKeepTheSearchTextAndTheAuthor() {
        FakeHttpServletRequest search = FakeHttpServletRequest.get().param("action", "search").param("q", "пул & <b>")
                .param("page", "2");
        assertEquals("/blog/search?q=%D0%BF%D1%83%D0%BB+%26+%3Cb%3E&lang=ru", PostLanguage.filterUrl(search.proxy(), "ru"));
        FakeHttpServletRequest author = FakeHttpServletRequest.get().param("action", "userPost").param("userLogin", "writer");
        assertEquals("/blog/author/writer/posts?lang=en", PostLanguage.filterUrl(author.proxy(), "en"));
    }

    @Test
    void testAnUnknownLanguageClearsTheFilter() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "latestPost").param("lang", "ru");

        assertEquals("/blog/", PostLanguage.filterUrl(request.proxy(), "de"));
        assertEquals("/blog/", PostLanguage.filterUrl(request.proxy(), null));
    }

    @Test
    void testAListOutsideTheReadingPagesKeepsTheControllersAddress() {
        FakeHttpServletRequest saved = FakeHttpServletRequest.get().param("action", "saved").param("page", "2")
                .param("lang", "en");

        assertEquals("/blog/controller?action=saved&lang=ru", PostLanguage.filterUrl(saved.proxy(), "ru"));
        assertEquals("/blog/controller?action=saved", PostLanguage.filterUrl(saved.proxy(), ""));
    }
}
