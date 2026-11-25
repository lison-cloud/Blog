package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.User;

class SessionUserTest {

    private static final SessionUser ADMIN = new SessionUser(1, "admin", "admin");
    private static final SessionUser WRITER = new SessionUser(2, "writer", "writer");
    private static final SessionUser USER = new SessionUser(6, "Andrey2008", "user");

    @Test
    void testRoles() {
        assertTrue(ADMIN.isAdmin());
        assertTrue(ADMIN.isWriter());
        assertFalse(WRITER.isAdmin());
        assertTrue(WRITER.isWriter());
        assertFalse(USER.isAdmin());
        assertFalse(USER.isWriter());
    }

    @Test
    void testAuthorMayDeleteOwnContentAndAdminAnyone() {
        assertTrue(WRITER.isAuthor("writer"));
        assertFalse(WRITER.isAuthor("alexey"));
        assertTrue(WRITER.mayDelete("writer"));
        assertFalse(WRITER.mayDelete("alexey"));
        assertTrue(USER.mayDelete("Andrey2008"));
        assertFalse(USER.mayDelete("writer"));
        assertTrue(ADMIN.mayDelete("writer"));
        assertFalse(ADMIN.isAuthor("writer"));
        // logins are compared exactly; the session copy comes from the database
        assertFalse(WRITER.mayDelete(null));
    }

    @Test
    void testAnonymousRequestHasNoSessionUser() {
        assertFalse(SessionUser.of(FakeHttpServletRequest.get().proxy()).isPresent());
        assertFalse(SessionUser.of(FakeHttpServletRequest.get().session(new FakeHttpSession()).proxy()).isPresent());
    }

    @Test
    void testLogInKeepsIdLoginAndRoleUnderANewSessionId() {
        FakeHttpSession session = new FakeHttpSession();
        String before = session.id();
        FakeHttpServletRequest request = FakeHttpServletRequest.post().session(session);
        User user = new User();
        user.setId(2);
        user.setLogin("writer");
        user.setUserRole("writer");

        SessionUser.logIn(request.proxy(), user);

        assertNotEquals(before, session.id());
        SessionUser stored = SessionUser.of(request.proxy()).get();
        assertSame(stored, session.attribute(SessionUser.ATTRIBUTE));
        assertEquals(2, stored.getId());
        assertEquals("writer", stored.getLogin());
        assertEquals("writer", stored.getRole());
    }

}
