package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;

class PaginationTest {

    @Test
    void testKeepsTheOtherParametersAndSetsThePage() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "relatedPost")
                .param("category", "develop");

        assertEquals("/blog/controller?action=relatedPost&category=develop&page=2",
                Pagination.url(request.proxy(), 2));
    }

    @Test
    void testReplacesThePageNumberAndLeavesItOutForPageOne() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "latestPost")
                .param("page", "3");

        assertEquals("/blog/controller?action=latestPost&page=4", Pagination.url(request.proxy(), 4));
        assertEquals("/blog/controller?action=latestPost", Pagination.url(request.proxy(), 1));
    }

    @Test
    void testWithoutParametersIsTheControllerAlone() {
        assertEquals("/blog/controller", Pagination.url(FakeHttpServletRequest.get().proxy(), 1));
        assertEquals("/blog/controller?page=2", Pagination.url(FakeHttpServletRequest.get().proxy(), 2));
    }

    @Test
    void testEncodesValuesSoTheyCannotAddParametersOrMarkup() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "relatedPost")
                .param("tag", "C# & .NET <b>\"x\"=1?page=9");

        assertEquals("/blog/controller?action=relatedPost&tag=C%23+%26+.NET+%3Cb%3E%22x%22%3D1%3Fpage%3D9&page=2",
                Pagination.url(request.proxy(), 2));
    }

    @Test
    void testEncodesCyrillicAsUtf8() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "search").param("q", "пул");

        assertEquals("/blog/controller?action=search&q=%D0%BF%D1%83%D0%BB&page=3", Pagination.url(request.proxy(), 3));
    }
}
