package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;

class LocaleFilterTest {

    private static final String TARGET = "/blog/controller?action=postDetail&postSlug=pools";

    /** Switches to the language from a link that names its page and returns the session's lang afterwards */
    private static Object switchTo(String language) throws Exception {
        FakeHttpSession session = new FakeHttpSession();
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new LocaleFilter().doFilter(FakeHttpServletRequest.get().session(session).param("language", language)
                .param("target", TARGET).proxy(), response.proxy(), (request, resp) -> {
                    throw new AssertionError("a language switch redirects instead of going on");
                });
        assertEquals(TARGET, response.redirectedTo());
        return session.attribute("lang");
    }

    /** Switches to ru with the target, if not null, and returns where the browser is sent */
    private static String redirectOf(String target, String contextPath) throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().contextPath(contextPath).param("language", "ru");
        if (target != null) {
            request.param("target", target);
        }
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new LocaleFilter().doFilter(request.proxy(), response.proxy(), (req, resp) -> {
            throw new AssertionError("a language switch redirects instead of going on");
        });
        assertEquals("ru", request.session().attribute("lang"));
        return response.redirectedTo();
    }

    @Test
    void testKnownLanguagesAreTaken() throws Exception {
        assertEquals("ru", switchTo("ru"));
        assertEquals("en", switchTo("en"));
    }

    @Test
    void testUnknownLanguageIsIgnored() throws Exception {
        // nothing stored: the pages are in English when the session has no language
        assertNull(switchTo("de"));
        assertNull(switchTo("\"><script>"));
    }

    @Test
    void testASwitchWithoutATargetGoesHome() throws Exception {
        assertEquals("/blog/", redirectOf(null, "/blog"));
        assertEquals("/journal/", redirectOf(null, "/journal"));
        assertEquals("/", redirectOf(null, ""));
    }

    /** A session written before the filter stopped remembering pages still holds one; it is not followed */
    @Test
    void testALatestPageLeftInTheSessionIsNotFollowed() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with("latest", "http://localhost:8080/blog/tags");
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        new LocaleFilter().doFilter(FakeHttpServletRequest.get().session(session).param("language", "ru").proxy(),
                response.proxy(), (request, resp) -> {
                    throw new AssertionError("a language switch redirects instead of going on");
                });

        assertEquals("/blog/", response.redirectedTo());
    }

    @Test
    void testAPlainGetCreatesNoSession() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "latestPost");

        new LocaleFilter().doFilter(request.proxy(), new FakeHttpServletResponse().proxy(), (req, resp) -> {
        });

        assertNull(request.session(), "nothing to store, so no session");
    }

    @Test
    void testTheRssFeedCreatesNoSession() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "rss");

        new LocaleFilter().doFilter(request.proxy(), new FakeHttpServletResponse().proxy(), (req, resp) -> {
        });

        assertNull(request.session());
    }

    /** A page view leaves the session as it was, so the session store has nothing to write */
    @Test
    void testAPageViewWritesNothingToTheSession() throws Exception {
        for (FakeHttpServletRequest request : new FakeHttpServletRequest[] {
                FakeHttpServletRequest.get().param("action", "tags"), FakeHttpServletRequest.get().path("/tag", "/C++"),
                FakeHttpServletRequest.post().param("action", "sendComment") }) {
            FakeHttpSession session = new FakeHttpSession().with("lang", "ru");

            new LocaleFilter().doFilter(request.session(session).proxy(), new FakeHttpServletResponse().proxy(),
                    (req, resp) -> {
                    });

            assertEquals(Collections.singleton("lang"), session.attributeNames());
            assertEquals("ru", session.attribute("lang"));
        }
    }

    @Test
    void testAPageThatOpensASessionGetsNothingFromTheFilter() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "tags");

        // the page needed a session, e.g. for the CSRF token of a form
        new LocaleFilter().doFilter(request.proxy(), new FakeHttpServletResponse().proxy(),
                (req, resp) -> ((jakarta.servlet.http.HttpServletRequest) req).getSession());

        assertTrue(request.session().attributeNames().isEmpty());
    }

    /** The language links name the page they are on, so a reader without a session comes back to it */
    @Test
    void testASwitchGoesBackToTheSafePageTheLinkNames() throws Exception {
        assertEquals(TARGET, redirectOf(TARGET, "/blog"));
    }

    @Test
    void testASwitchGoesBackToTheReadableAddressTheLinkNames() throws Exception {
        for (String target : new String[] { "/blog/post/%D0%BF%D1%80%D0%B8", "/blog/tag/Big%20Data?page=2", "/blog/",
                "/blog/author/writer/comments", "/blog/archive/2022/01", "/blog/?lang=ru" }) {
            assertEquals(target, redirectOf(target, "/blog"), target);
        }
        assertEquals("/post/a", redirectOf("/post/a", ""));
    }

    @Test
    void testAnUnsafeTargetGoesHome() throws Exception {
        for (String target : new String[] { "https://evil.example/", "//evil.example/blog/controller",
                "/blog/controller?x=\r\nSet-Cookie:%20a=b", "/other/controller", "http://localhost:8080/blog/tags",
                "/blog/post/a/../../../evil", "/blog//evil.example/post/a", "/blog/post/a%2F..", "/blog/css/main.css",
                "/blog/post/a?x=\r\nSet-Cookie:%20a=b", "" }) {
            assertEquals("/blog/", redirectOf(target, "/blog"), target);
        }
    }
}
