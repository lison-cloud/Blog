package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        assertEquals("en", switchTo("de"));
        assertEquals("en", switchTo("\"><script>"));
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
}
