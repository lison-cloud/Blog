package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Account;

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
    void testOnlyTheAuthorMayEditNotEvenAnAdmin() {
        assertTrue(USER.mayEdit(USER.getId()));
        assertFalse(USER.mayEdit(WRITER.getId()));
        assertFalse(ADMIN.mayEdit(WRITER.getId()));
        assertTrue(ADMIN.mayEdit(ADMIN.getId()));
    }

    @Test
    void testMayDeleteByAuthorIdComparesIds() {
        assertTrue(WRITER.mayDelete(WRITER.getId()));
        assertFalse(WRITER.mayDelete(USER.getId()));
        assertTrue(USER.mayDelete(USER.getId()));
        assertTrue(ADMIN.mayDelete(WRITER.getId()));
        // the id is what counts: the same id under a login the session has not seen yet is still the author
        assertTrue(new SessionUser(USER.getId(), "renamed", "user").mayDelete(USER.getId()));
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
        Account user = new Account(2, "writer", "writer", "stamp");

        SessionUser.logIn(request.proxy(), user);

        assertNotEquals(before, session.id());
        SessionUser stored = SessionUser.of(request.proxy()).get();
        assertSame(stored, session.attribute(SessionUser.ATTRIBUTE));
        assertEquals(2, stored.getId());
        assertEquals("writer", stored.getLogin());
        assertEquals("writer", stored.getRole());
        assertEquals("stamp", stored.getPasswordStamp());
    }

    @Test
    void testLogOutInvalidatesTheSessionAndKeepsOnlyTheLanguage() {
        FakeHttpSession session = new FakeHttpSession().with(SessionUser.ATTRIBUTE, new SessionUser(2, "writer", "writer"))
                .with(SessionUser.LANGUAGE_ATTRIBUTE, "ru");
        FakeHttpServletRequest request = FakeHttpServletRequest.post().session(session);

        SessionUser.logOut(request.proxy());

        assertTrue(session.isInvalidated());
        assertFalse(SessionUser.of(request.proxy()).isPresent());
        assertEquals("ru", request.proxy().getSession().getAttribute(SessionUser.LANGUAGE_ATTRIBUTE));
    }

    @Test
    void testUsersAreEqualWhenIdLoginRoleAndStampAre() {
        SessionUser user = new SessionUser(2, "writer", "writer", "s");
        assertEquals(user, new SessionUser(2, "writer", "writer", "s"));
        assertEquals(user.hashCode(), new SessionUser(2, "writer", "writer", "s").hashCode());
        assertNotEquals(user, new SessionUser(2, "writer", "admin", "s"));
        assertNotEquals(user, new SessionUser(2, "writer2", "writer", "s"));
        assertNotEquals(user, new SessionUser(2, "writer", "writer", "t"));
    }

}
