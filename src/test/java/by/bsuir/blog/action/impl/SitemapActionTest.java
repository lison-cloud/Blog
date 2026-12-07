package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;

class SitemapActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new SitemapAction(this.blog.postService);

    SitemapActionTest() {
        this.blog.post("pools", this.blog.anna);
        this.blog.post("пул потоков", this.blog.boris);
        this.blog.draft("secret", this.blog.anna);
        this.blog.scheduled("later", this.blog.anna);
    }

    @Test
    void testWritesTheSitemapOfTheVisiblePagesWithAbsoluteReadableAddresses() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().server("https", "blog.example.com", 443);
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        assertEquals(ActionResult.written(), this.action.execute(request.proxy(), response.proxy()));

        assertEquals("application/xml; charset=UTF-8", response.contentType());
        String xml = response.body();
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"), xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/blog/</loc>"), xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/blog/post/pools</loc><lastmod>"), xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/blog/post/%D0%BF%D1%83%D0%BB%20%D0%BF%D0%BE%D1%82%D0%BE%D0%BA%D0%BE%D0%B2</loc>"), xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/blog/category/java</loc>"), xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/blog/archive/2026/01</loc>"), xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/blog/tags</loc>"), xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/blog/about</loc>"), xml);
        assertFalse(xml.contains("secret"), "a draft is not in the sitemap");
        assertFalse(xml.contains("later"), "a scheduled post is not in the sitemap before its date");
        assertFalse(xml.contains("/category/life"), "a category without visible posts is left out");
        assertNull(request.session(), "the sitemap opens no session");
    }
}
