package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.service.PostService;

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
        assertEquals(ActionResult.written(), this.action.execute(request.proxy(), response.proxy()));
        return response;
    }

    @Test
    void testWritesTheFeedOfPublishedPostsWithAbsoluteLinks() throws Exception {
        FakeHttpServletResponse response = run(FakeHttpServletRequest.get().server("https", "blog.example.com", 443)
                .session(new FakeHttpSession()));

        assertEquals("application/rss+xml; charset=UTF-8", response.contentType());
        String xml = response.body();
        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"), xml);
        assertTrue(xml.contains("<link>https://blog.example.com/blog/post/pools</link>"),
                xml);
        assertFalse(xml.contains("secret"), "a draft is not in the feed");
        assertFalse(xml.contains("later"), "a scheduled post is not in the feed before its date");
        assertTrue(xml.contains("<language>en</language>"), xml);
        assertTrue(xml.contains("<copyright>Posts and comments are published under CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/) by their authors.</copyright>"), xml);
    }

    @Test
    void testTheChannelIsInTheSessionsLanguage() throws Exception {
        String xml = run(FakeHttpServletRequest.get().session(new FakeHttpSession().with("lang", "ru"))).body();

        assertTrue(xml.contains("<language>ru</language>"), xml);
        assertTrue(xml.contains("<title>Блог</title>"), xml);
        assertTrue(xml.contains("<copyright>Посты и комментарии публикуются их авторами по лицензии CC BY 4.0"), xml);
    }

    @Test
    void testAMissingFirstPageGivesAnEmptyFeed() throws Exception {
        PostService none = (PostService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { PostService.class }, (proxy, method, args) -> {
                    if ("getLatestPost".equals(method.getName())) {
                        return Optional.empty();
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        assertEquals(ActionResult.written(), new RssAction(none).execute(
                FakeHttpServletRequest.get().session(new FakeHttpSession()).proxy(), response.proxy()));

        assertTrue(response.body().contains("<channel>"), response.body());
        assertFalse(response.body().contains("<item>"), response.body());
    }


    @Test
    void testAFeedReaderWithoutASessionGetsEnglishAndNoSession() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        String xml = run(request).body();

        assertTrue(xml.contains("<language>en</language>"), xml);
        assertNull(request.session(), "the feed must not create a session");
    }

    @Test
    void testTheFeedOfOneLanguageHasItsPostsAChannelInItAndItsOwnAddress() throws Exception {
        this.blog.post("пулы", this.blog.boris).setLanguage("ru");

        String xml = run(FakeHttpServletRequest.get().param(Action.LANGUAGE_FILTER, "ru")).body();

        assertTrue(xml.contains("/post/%D0%BF%D1%83%D0%BB%D1%8B</link>"), xml);
        assertFalse(xml.contains("/post/pools"), "an English post in the Russian feed");
        assertTrue(xml.contains("<language>ru</language>"), xml);
        assertTrue(xml.contains("<title>Блог</title>"), xml);
        assertTrue(xml.contains("<atom:link href=\"http://localhost:8080/blog/feed.xml?lang=ru\" rel=\"self\""), xml);
        String english = run(FakeHttpServletRequest.get().param(Action.LANGUAGE_FILTER, "en")).body();
        assertTrue(english.contains("/post/pools</link>") && !english.contains("%D0%BF"), english);
        // an unknown value is the feed of every language
        String every = run(FakeHttpServletRequest.get().param(Action.LANGUAGE_FILTER, "de")).body();
        assertTrue(every.contains("/post/pools</link>") && every.contains("%D0%BF"), every);
        assertTrue(every.contains("<atom:link href=\"http://localhost:8080/blog/feed.xml\" rel=\"self\""), every);
    }
}
