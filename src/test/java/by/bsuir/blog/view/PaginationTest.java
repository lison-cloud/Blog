package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;

class PaginationTest {

    @Test
    void testAReadingListKeepsItsReadableAddressAndSetsThePage() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "relatedPost")
                .param("category", "develop");

        assertEquals("/blog/category/develop?page=2", Pagination.url(request.proxy(), 2));
        assertEquals("/journal/category/develop?page=2", Pagination.url(request.contextPath("/journal").proxy(), 2));
    }

    @Test
    void testReplacesThePageNumberAndLeavesItOutForPageOne() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "latestPost")
                .param("page", "3");

        assertEquals("/blog/?page=4", Pagination.url(request.proxy(), 4));
        assertEquals("/blog/", Pagination.url(request.proxy(), 1));
    }

    @Test
    void testWithoutParametersIsTheHomePage() {
        assertEquals("/blog/", Pagination.url(FakeHttpServletRequest.get().proxy(), 1));
        assertEquals("/blog/?page=2", Pagination.url(FakeHttpServletRequest.get().proxy(), 2));
    }

    @Test
    void testEncodesValuesSoTheyCannotAddParametersOrMarkup() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "relatedPost")
                .param("tag", "C# & .NET <b>\"x\"=1?page=9");

        assertEquals("/blog/tag/C%23%20%26%20.NET%20%3Cb%3E%22x%22%3D1%3Fpage%3D9?page=2",
                Pagination.url(request.proxy(), 2));
    }

    @Test
    void testEncodesCyrillicAsUtf8() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "search").param("q", "пул");

        assertEquals("/blog/search?q=%D0%BF%D1%83%D0%BB&page=3", Pagination.url(request.proxy(), 3));
    }

    @Test
    void testAnotherListKeepsTheControllersAddressWithItsParameters() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "adminUsers").param("page", "2");

        assertEquals("/blog/controller?action=adminUsers&page=3", Pagination.url(request.proxy(), 3));
        assertEquals("/blog/controller?action=adminUsers", Pagination.url(request.proxy(), 1));
    }

    @Test
    void testTheLanguageFilterIsKeptOnEveryPage() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "relatedPost")
                .param("category", "develop").param("lang", "ru").param("page", "2");

        assertEquals("/blog/category/develop?lang=ru&page=3", Pagination.url(request.proxy(), 3));
        assertEquals("/blog/category/develop?lang=ru", Pagination.url(request.proxy(), 1));
        FakeHttpServletRequest search = FakeHttpServletRequest.get().param("action", "search").param("q", "pool")
                .param("lang", "en");
        assertEquals("/blog/search?q=pool&lang=en&page=2", Pagination.url(search.proxy(), 2));
    }
}
