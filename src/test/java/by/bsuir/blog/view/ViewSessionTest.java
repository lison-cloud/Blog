package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.security.SessionUser;

class ViewSessionTest {

    @Test
    void testWithoutASessionTheReaderIsAnonymousInEnglishAndNoSessionIsCreated() {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        assertEquals("en", ViewSession.language(request.proxy()));
        assertNull(ViewSession.account(request.proxy()));
        assertNull(request.session());
    }

    @Test
    void testTheSessionsLanguageAndUserAreRead() {
        SessionUser anna = new SessionUser(1, "anna", "writer");
        HttpServletRequest request = FakeHttpServletRequest.get()
                .session(new FakeHttpSession().with("lang", "ru").with(SessionUser.ATTRIBUTE, anna)).proxy();

        assertEquals("ru", ViewSession.language(request));
        assertEquals(anna, ViewSession.account(request));
    }

    @Test
    void testAnUnknownLanguageIsEnglish() {
        assertEquals("en", ViewSession.language(
                FakeHttpServletRequest.get().session(new FakeHttpSession().with("lang", "de")).proxy()));
    }

    @Test
    void testTheCurrentPageIsTheAddressTheBrowserAskedFor() {
        FakeHttpServletRequest direct = FakeHttpServletRequest.get().param("action", "tags");
        assertEquals("/blog/controller?action=tags", ViewSession.currentPage(direct.proxy()));

        // a view shown by the controller's forward: the request the forward came from
        HttpServletRequest forwarded = FakeHttpServletRequest.get().proxy();
        forwarded.setAttribute(RequestDispatcher.FORWARD_REQUEST_URI, "/blog/controller");
        forwarded.setAttribute(RequestDispatcher.FORWARD_QUERY_STRING, "action=postDetail&postSlug=pools");
        assertEquals("/blog/controller?action=postDetail&postSlug=pools", ViewSession.currentPage(forwarded));

        // a readable address, which the router forwarded to the controller and the controller to its view
        HttpServletRequest routed = FakeHttpServletRequest.get().proxy();
        routed.setAttribute(RequestDispatcher.FORWARD_REQUEST_URI, "/blog/tag/C%2B%2B");
        routed.setAttribute(RequestDispatcher.FORWARD_QUERY_STRING, "page=2");
        assertEquals("/blog/tag/C%2B%2B?page=2", ViewSession.currentPage(routed));
    }

    @Test
    void testAFormsAnswerOrAnErrorPageHasNoPageToComeBackTo() {
        assertNull(ViewSession.currentPage(FakeHttpServletRequest.post().param("action", "login").proxy()));
        HttpServletRequest error = FakeHttpServletRequest.get().proxy();
        error.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/blog/nothing");
        assertNull(ViewSession.currentPage(error));
    }

}
