package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Account;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserInfoRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.impl.UserServiceImpl;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

/** {@link AccountCheck} with the real user service on the in-memory repositories */
class AccountCheckTest {

    private final FakeUserRepository users = new FakeUserRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final UserService userService = new UserServiceImpl(this.users, new FakeUserRoleRepository(),
            new FakeUserInfoRepository(),
            new FakePostRepository(this.users, new FakeCategoryRepository(), new FakeTagRepository(), this.comments),
            this.comments, new AuthenticationUtilImpl(), new FakeTransactions());
    private final AccountCheck check = new AccountCheck(this.userService);

    /** Andrey, a user, logged in in this session as the session would have him after log-in */
    private final UserEntity andrey;
    private final FakeHttpSession session = new FakeHttpSession().with(SessionUser.LANGUAGE_ATTRIBUTE, "ru");
    private final FakeHttpServletRequest request = FakeHttpServletRequest.get().session(this.session);

    AccountCheckTest() throws Exception {
        UserEntity entity = new UserEntity();
        entity.setEmail("andrey@example.com");
        entity.setLogin("Andrey2008");
        entity.setPasswordHash(new AuthenticationUtilImpl().createNewPassword("Andrey2008-dev"));
        entity.setUserRoleId(FakeUserRoleRepository.USER);
        this.andrey = this.users.insert(entity);
        Account account = this.userService.getAccount(this.andrey.getId()).get();
        this.session.with(SessionUser.ATTRIBUTE, SessionUser.of(account));
    }

    private SessionUser sessionUser() {
        return SessionUser.of(this.request.proxy()).orElse(null);
    }

    @Test
    void testAnUnchangedAccountKeepsTheSessionAsItIs() throws Exception {
        SessionUser before = sessionUser();

        this.check.check(this.request.proxy());

        assertSame(before, sessionUser());
        assertFalse(this.session.isInvalidated());
    }

    @Test
    void testAPromotionTakesEffectOnTheNextRequest() throws Exception {
        assertFalse(sessionUser().isWriter());
        this.andrey.setUserRoleId(FakeUserRoleRepository.WRITER);

        this.check.check(this.request.proxy());

        assertEquals("writer", sessionUser().getRole());
        assertTrue(sessionUser().isWriter());
        assertFalse(this.session.isInvalidated(), "the session goes on");
    }

    @Test
    void testADemotionTakesEffectOnTheNextRequest() throws Exception {
        this.andrey.setUserRoleId(FakeUserRoleRepository.ADMIN);
        this.check.check(this.request.proxy());
        assertTrue(sessionUser().isAdmin());

        this.andrey.setUserRoleId(FakeUserRoleRepository.USER);
        this.check.check(this.request.proxy());

        assertFalse(sessionUser().isAdmin());
        assertFalse(sessionUser().isWriter());
    }

    @Test
    void testAChangedLoginIsCopiedToTheSession() throws Exception {
        this.andrey.setLogin("Andrey2009");

        this.check.check(this.request.proxy());

        assertEquals("Andrey2009", sessionUser().getLogin());
    }

    @Test
    void testAResetPasswordEndsTheSessionAndKeepsTheLanguage() throws Exception {
        this.andrey.setPasswordHash(new AuthenticationUtilImpl().createNewPassword("temporary"));

        this.check.check(this.request.proxy());

        assertTrue(this.session.isInvalidated());
        assertNull(sessionUser(), "the request goes on as anonymous");
        assertEquals("ru", this.request.session().attribute(SessionUser.LANGUAGE_ATTRIBUTE));
    }

    @Test
    void testTheSamePasswordSetAgainStillEndsTheSession() throws Exception {
        // bcrypt salts every hash anew, so setting a password is always a change of the stamp
        this.andrey.setPasswordHash(new AuthenticationUtilImpl().createNewPassword("Andrey2008-dev"));

        this.check.check(this.request.proxy());

        assertTrue(this.session.isInvalidated());
    }

    @Test
    void testADeletedAccountEndsTheSession() throws Exception {
        this.users.removeById(this.andrey.getId());

        this.check.check(this.request.proxy());

        assertTrue(this.session.isInvalidated());
        assertNull(sessionUser());
    }

    @Test
    void testAnonymousRequestsAreLeftAlone() throws Exception {
        FakeHttpServletRequest noSession = FakeHttpServletRequest.get();
        this.check.check(noSession.proxy());
        assertNull(noSession.session(), "no session is created");

        FakeHttpSession anonymous = new FakeHttpSession().with(SessionUser.LANGUAGE_ATTRIBUTE, "en");
        this.check.check(FakeHttpServletRequest.get().session(anonymous).proxy());
        assertFalse(anonymous.isInvalidated());
    }

}
