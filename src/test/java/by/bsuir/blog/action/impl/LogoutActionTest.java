package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.security.SessionUser;

class LogoutActionTest {

    @Test
    void testLogOutEndsTheSessionButKeepsTheLanguage() throws Exception {
        FakeHttpSession session = new FakeHttpSession().with(SessionUser.ATTRIBUTE, new SessionUser(1, "anna", "writer"))
                .with("csrf", "token").with("lang", "ru");
        FakeHttpServletRequest request = FakeHttpServletRequest.post().session(session);

        assertEquals(ActionResult.home(), new LogoutAction().execute(request.proxy(), new FakeHttpServletResponse().proxy()));

        assertTrue(session.isInvalidated());
        FakeHttpSession next = request.session();
        assertEquals("ru", next.attribute("lang"));
        assertNull(next.attribute(SessionUser.ATTRIBUTE));
        assertNull(next.attribute("csrf"));
    }

    @Test
    void testLogOutWithoutASessionDoesNothing() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.post();

        assertEquals(ActionResult.home(), new LogoutAction().execute(request.proxy(), new FakeHttpServletResponse().proxy()));
    }
}
