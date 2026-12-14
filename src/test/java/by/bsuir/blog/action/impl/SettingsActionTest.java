package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserInfoRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.impl.UserServiceImpl;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;
import by.bsuir.blog.view.Notice;

/**
 * The settings page and its three forms ({@link SettingsAction}, {@link UpdateProfileAction},
 * {@link UpdateAccountAction}, {@link ChangePasswordAction}) with the real user service on the
 * in-memory repositories; Anna (anna@example.com / anna-dev) is logged in
 */
class SettingsActionTest {

    private final FakeUserRepository users = new FakeUserRepository();
    private final FakeUserInfoRepository infos = new FakeUserInfoRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final UserService userService = new UserServiceImpl(this.users, new FakeUserRoleRepository(), this.infos,
            new FakePostRepository(this.users, new FakeCategoryRepository(), new FakeTagRepository(), this.comments),
            this.comments, new AuthenticationUtilImpl(), new FakeTransactions());

    private final UserEntity anna;
    private final FakeHttpSession session = new FakeHttpSession();

    SettingsActionTest() throws Exception {
        UserInfo info = new UserInfo();
        info.setName("Anna");
        this.infos.insert(info);
        UserEntity entity = new UserEntity();
        entity.setEmail("anna@example.com");
        entity.setLogin("anna");
        entity.setPasswordHash(new AuthenticationUtilImpl().createNewPassword("anna-dev"));
        entity.setUserRoleId(FakeUserRoleRepository.WRITER);
        entity.setUserInfoId(info.getId());
        this.anna = this.users.insert(entity);
        this.session.with(SessionUser.ATTRIBUTE, SessionUser.of(this.userService.getAccount(this.anna.getId()).get()));
    }

    private FakeHttpServletRequest post(String... params) {
        FakeHttpServletRequest request = FakeHttpServletRequest.post().session(this.session);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return request;
    }

    private static ActionResult run(Action action, FakeHttpServletRequest request) throws Exception {
        return action.execute(request.proxy(), new FakeHttpServletResponse().proxy());
    }

    @Test
    void testThePageShowsTheStoredAccountAndTheNoticeOnce() throws Exception {
        Notice.flash(FakeHttpServletRequest.get().session(this.session).proxy(), Notice.success("blog.profilesaved"));
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(this.session);

        assertEquals(SettingsAction.VIEW, run(new SettingsAction(this.userService), request));

        assertEquals("anna", ((User) request.attribute("user")).getLogin());
        assertEquals("blog.profilesaved", ((Notice) request.attribute(Notice.ATTRIBUTE)).getKey());
        assertNull(this.session.attribute(Notice.ATTRIBUTE), "shown once");
    }

    @Test
    void testTheProfileFormSavesTheNameAndRedirectsWithANotice() throws Exception {
        ActionResult view = run(new UpdateProfileAction(this.userService), post("name", "Анна", "surname", "Каренина"));

        assertEquals(SettingsAction.PAGE, view);
        assertEquals("Каренина", this.infos.find(this.anna.getUserInfoId()).get().getSurname());
        assertEquals("blog.profilesaved", ((Notice) this.session.attribute(Notice.ATTRIBUTE)).getKey());
    }

    @Test
    void testATooLongNameShowsTheFormAgainWithItsMessage() throws Exception {
        FakeHttpServletRequest request = post("name", new String(new char[51]).replace('\0', 'x'), "surname", "");

        assertEquals(SettingsAction.VIEW, run(new UpdateProfileAction(this.userService), request));

        assertEquals(true, request.attribute("profile_failure"));
        assertEquals("blog.profileinvalid", request.attribute("failure_message"));
        assertEquals("Anna", this.infos.find(this.anna.getUserInfoId()).get().getName());
    }

    @Test
    void testTheProfileFormSavesTheBioAndRefusesATooLongOne() throws Exception {
        assertEquals(SettingsAction.PAGE, run(new UpdateProfileAction(this.userService),
                post("name", "Anna", "surname", "", "bio", "I write about pools.\r\nAnd queues.")));
        assertEquals("I write about pools.\nAnd queues.", this.infos.find(this.anna.getUserInfoId()).get().getBio());

        FakeHttpServletRequest request = post("name", "Anna", "surname", "", "bio",
                new String(new char[501]).replace('\0', 'x'));
        assertEquals(SettingsAction.VIEW, run(new UpdateProfileAction(this.userService), request));
        assertEquals("blog.profileinvalid", request.attribute("failure_message"));
        assertEquals("I write about pools.\nAnd queues.", this.infos.find(this.anna.getUserInfoId()).get().getBio());
    }

    @Test
    void testTheAccountFormNeedsTheCurrentPassword() throws Exception {
        FakeHttpServletRequest request = post("email", "anna.k@example.com", "login", "annak", "password", "wrong");

        assertEquals(SettingsAction.VIEW, run(new UpdateAccountAction(this.userService), request));

        assertEquals(true, request.attribute("account_failure"));
        assertEquals("blog.wrongpassword", request.attribute("failure_message"));
        assertEquals("anna", this.anna.getLogin());
    }

    @Test
    void testAChangedLoginReachesTheSessionOnTheNextRequest() throws Exception {
        ActionResult view = run(new UpdateAccountAction(this.userService),
                post("email", "anna.k@example.com", "login", "annak", "password", "anna-dev"));
        assertEquals(SettingsAction.PAGE, view);
        assertEquals("annak", this.anna.getLogin());

        // the redirect: the controller's account check copies the new login
        new AccountCheck(this.userService).check(FakeHttpServletRequest.get().session(this.session).proxy());

        assertEquals("annak", ((SessionUser) this.session.attribute(SessionUser.ATTRIBUTE)).getLogin());
        assertFalse(this.session.isInvalidated());
    }

    @Test
    void testATakenLoginIsItsOwnMessage() throws Exception {
        UserEntity boris = new UserEntity();
        boris.setEmail("boris@example.com");
        boris.setLogin("boris");
        boris.setPasswordHash("x");
        this.users.insert(boris);
        FakeHttpServletRequest request = post("email", "anna@example.com", "login", "boris", "password", "anna-dev");

        run(new UpdateAccountAction(this.userService), request);

        assertEquals("blog.logintaken", request.attribute("failure_message"));
    }

    @Test
    void testDifferentNewPasswordsAreRefusedBeforeAnythingElse() throws Exception {
        String hash = this.anna.getPasswordHash();
        FakeHttpServletRequest request = post("password", "anna-dev", "newPassword", "one", "passwordRepeat", "two");

        assertEquals(SettingsAction.VIEW, run(new ChangePasswordAction(this.userService), request));

        assertEquals(true, request.attribute("password_failure"));
        assertEquals("blog.passwordmismatch", request.attribute("failure_message"));
        assertEquals(hash, this.anna.getPasswordHash());
    }

    @Test
    void testAWrongCurrentPasswordChangesNothing() throws Exception {
        String hash = this.anna.getPasswordHash();
        FakeHttpServletRequest request = post("password", "anna", "newPassword", "new", "passwordRepeat", "new");

        run(new ChangePasswordAction(this.userService), request);

        assertEquals("blog.wrongpassword", request.attribute("failure_message"));
        assertEquals(hash, this.anna.getPasswordHash());
    }

    @Test
    void testANewPasswordKeepsThisSessionUnderANewIdAndEndsTheOthers() throws Exception {
        FakeHttpSession other = new FakeHttpSession().with(SessionUser.ATTRIBUTE, this.session.attribute(SessionUser.ATTRIBUTE));
        String before = this.session.id();

        ActionResult view = run(new ChangePasswordAction(this.userService),
                post("password", "anna-dev", "newPassword", "новый", "passwordRepeat", "новый"));

        assertEquals(SettingsAction.PAGE, view);
        assertTrue(this.userService.authenticate("anna@example.com", "новый").isPresent());
        assertNotEquals(before, this.session.id());
        AccountCheck check = new AccountCheck(this.userService);
        check.check(FakeHttpServletRequest.get().session(this.session).proxy());
        assertFalse(this.session.isInvalidated(), "this session was logged in with the new password");
        check.check(FakeHttpServletRequest.get().session(other).proxy());
        assertTrue(other.isInvalidated(), "another session opened with the old password ends");
    }

}
