package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;

class RssActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new RssAction(this.blog.postService);

    RssActionTest() {
        this.blog.post("pools", this.blog.anna);
        this.blog.draft("secret", this.blog.anna);
        this.blog.scheduled("later", this.blog.anna);
    }

    private FakeHttpServletResponse run(FakeHttpServletRequest request) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        assertEquals(Action.RESPONSE_WRITTEN, this.action.execute(request.proxy(), response.proxy()));
        return response;
    }

    @Test
    void testWritesTheFeedOfPublishedPostsWithAbsoluteLinks() throws Exception {
        FakeHttpServletResponse response = run(FakeHttpServletRequest.get().server("https", "blog.example.com", 443)
                .session(new FakeHttpSession()));

        assertEquals("application/rss+xml; charset=UTF-8", response.contentType());
        String xml = response.body();
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"), xml);
        assertTrue(xml.contains("<link>https://blog.example.com/blog/controller?action=postDetail&amp;postSlug=pools</link>"),
                xml);
        assertFalse(xml.contains("secret"), "a draft is not in the feed");
        assertFalse(xml.contains("later"), "a scheduled post is not in the feed before its date");
        assertTrue(xml.contains("<language>en</language>"), xml);
    }

    @Test
    void testTheChannelIsInTheSessionsLanguage() throws Exception {
        String xml = run(FakeHttpServletRequest.get().session(new FakeHttpSession().with("lang", "ru"))).body();

        assertTrue(xml.contains("<language>ru</language>"), xml);
        assertTrue(xml.contains("<title>Блог</title>"), xml);
    }
}
