package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;

class LocaleFilterTest {

    private static final String LATEST = "http://localhost:8080/blog/controller?action=latestPost";

    /** Switches to the language and returns the session's lang afterwards */
    private static Object switchTo(String language) throws Exception {
        FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        new LocaleFilter().doFilter(FakeHttpServletRequest.get().session(session).param("language", language).proxy(),
                response.proxy(), (request, resp) -> {
                    throw new AssertionError("a language switch redirects instead of going on");
                });
        assertEquals(LATEST, response.redirectedTo());
        return session.attribute("lang");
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
    void testFirstSwitchGoesHomeInsteadOfRedirectingToItself() throws Exception {
        FakeHttpSession session = new FakeHttpSession();
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        new LocaleFilter().doFilter(FakeHttpServletRequest.get().session(session).param("language", "ru").proxy(),
                response.proxy(), (request, resp) -> {
                    throw new AssertionError("a language switch redirects instead of going on");
                });

        assertEquals("/blog/controller", response.redirectedTo());
        assertEquals("ru", session.attribute("lang"));
    }

    @Test
    void testPostIsNotRememberedAsTheLatestPage() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);

        new LocaleFilter().doFilter(FakeHttpServletRequest.post().session(session).proxy(),
                new FakeHttpServletResponse().proxy(), (request, resp) -> {
                });

        assertEquals(LATEST, session.attribute("latest"));
    }

    @Test
    void testTheRssFeedIsNotRememberedAsTheLatestPage() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);

        new LocaleFilter().doFilter(FakeHttpServletRequest.get().param("action", "rss").session(session).proxy(),
                new FakeHttpServletResponse().proxy(), (request, resp) -> {
                });

        assertEquals(LATEST, session.attribute("latest"));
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

    /** The language links name the page they are on, so a reader without a session comes back to it */
    @Test
    void testASwitchGoesBackToTheSafePageTheLinkNames() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("language", "ru")
                .param("target", "/blog/controller?action=postDetail&postSlug=pools");
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        new LocaleFilter().doFilter(request.proxy(), response.proxy(), (req, resp) -> {
            throw new AssertionError("a language switch redirects instead of going on");
        });

        assertEquals("/blog/controller?action=postDetail&postSlug=pools", response.redirectedTo());
        assertEquals("ru", request.session().attribute("lang"));
    }

    @Test
    void testAnUnsafeTargetIsIgnored() throws Exception {
        for (String target : new String[] { "https://evil.example/", "//evil.example/blog/controller",
                "/blog/controller?x=\r\nSet-Cookie:%20a=b", "/other/controller" }) {
            FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            new LocaleFilter().doFilter(FakeHttpServletRequest.get().session(session).param("language", "ru")
                    .param("target", target).proxy(), response.proxy(), (req, resp) -> {
                    });
            assertEquals(LATEST, response.redirectedTo(), target);
        }
    }

    @Test
    void testChoosingALanguageCreatesTheSession() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("language", "ru");
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        new LocaleFilter().doFilter(request.proxy(), response.proxy(), (req, resp) -> {
            throw new AssertionError("a language switch redirects instead of going on");
        });

        assertEquals("ru", request.session().attribute("lang"));
        assertEquals("/blog/controller", response.redirectedTo());
    }

    @Test
    void testAPageThatOpenedASessionIsRememberedAsTheLatestPage() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("action", "tags");

        // the page needed a session, e.g. for the CSRF token of a form
        new LocaleFilter().doFilter(request.proxy(), new FakeHttpServletResponse().proxy(),
                (req, resp) -> ((jakarta.servlet.http.HttpServletRequest) req).getSession());

        assertEquals("http://localhost:8080/blog/controller?action=tags", request.session().attribute("latest"));
    }

    @Test
    void testAGetIsRememberedInAnExistingSession() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);

        new LocaleFilter().doFilter(FakeHttpServletRequest.get().param("action", "tags").session(session).proxy(),
                new FakeHttpServletResponse().proxy(), (request, resp) -> {
                });

        assertEquals("http://localhost:8080/blog/controller?action=tags", session.attribute("latest"));
    }

    @Test
    void testAReadablePageIsRememberedByItsReadableAddress() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);

        new LocaleFilter().doFilter(FakeHttpServletRequest.get().path("/tag", "/C++").param("page", "2")
                .session(session).proxy(), new FakeHttpServletResponse().proxy(), (request, resp) -> {
                });

        assertEquals("http://localhost:8080/blog/tag/C++?page=2", session.attribute("latest"));
    }

    @Test
    void testTheReadableFeedSitemapAndRobotsAreNotRememberedAsTheLatestPage() throws Exception {
        for (String path : new String[] { "/feed.xml", "/sitemap.xml", "/robots.txt" }) {
            FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);

            new LocaleFilter().doFilter(FakeHttpServletRequest.get().path(path, null).session(session).proxy(),
                    new FakeHttpServletResponse().proxy(), (request, resp) -> {
                    });

            assertEquals(LATEST, session.attribute("latest"), path);
        }
    }

    @Test
    void testARedirectIsNotRememberedAsTheLatestPage() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);

        // an old address of a reading page, which the controller redirects to its readable one
        new LocaleFilter().doFilter(FakeHttpServletRequest.get().param("action", "tags").session(session).proxy(),
                new FakeHttpServletResponse().proxy(),
                (request, resp) -> ((jakarta.servlet.http.HttpServletResponse) resp).setStatus(301));

        assertEquals(LATEST, session.attribute("latest"));
    }

    @Test
    void testASwitchGoesBackToTheReadableAddressTheLinkNames() throws Exception {
        for (String target : new String[] { "/blog/post/%D0%BF%D1%80%D0%B8", "/blog/tag/Big%20Data?page=2", "/blog/",
                "/blog/author/writer/comments", "/blog/archive/2022/01" }) {
            FakeHttpServletRequest request = FakeHttpServletRequest.get().param("language", "ru").param("target", target);
            FakeHttpServletResponse response = new FakeHttpServletResponse();

            new LocaleFilter().doFilter(request.proxy(), response.proxy(), (req, resp) -> {
                throw new AssertionError("a language switch redirects instead of going on");
            });

            assertEquals(target, response.redirectedTo());
        }
    }

    @Test
    void testAnUnsafeReadableTargetIsIgnored() throws Exception {
        for (String target : new String[] { "/blog/post/a/../../../evil", "/blog//evil.example/post/a",
                "/blog/post/a%2F..", "/blog/css/main.css", "/blog/post/a?x=\r\nSet-Cookie:%20a=b" }) {
            FakeHttpSession session = new FakeHttpSession().with("latest", LATEST);
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            new LocaleFilter().doFilter(FakeHttpServletRequest.get().session(session).param("language", "ru")
                    .param("target", target).proxy(), response.proxy(), (req, resp) -> {
                    });
            assertEquals(LATEST, response.redirectedTo(), target);
        }
    }
}
