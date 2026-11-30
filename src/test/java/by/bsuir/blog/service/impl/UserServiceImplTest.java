package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.sql.Timestamp;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserInfoRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.RoleChangeRefusedException;
import by.bsuir.blog.service.exception.UserHasContentException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WrongPasswordException;
import by.bsuir.blog.service.util.AuthenticationUtil;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

class UserServiceImplTest {

    private final AuthenticationUtil authenticationUtil = new AuthenticationUtilImpl();

    private final FakeUserRepository users = new FakeUserRepository();
    private final FakeUserInfoRepository userInfos = new FakeUserInfoRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(this.users, new FakeCategoryRepository(),
            new FakeTagRepository(), this.comments);
    private final FakeTransactions transactions = new FakeTransactions();

    private final UserService service = new UserServiceImpl(this.users, new FakeUserRoleRepository(),
            this.userInfos, this.posts, this.comments, this.authenticationUtil, this.transactions);

    /** A stored writer, anna@example.com / anna-dev, with a user_info row */
    private final UserEntity anna;

    UserServiceImplTest() {
        UserInfo info = new UserInfo();
        info.setName("Anna");
        info.setRegisteredAt(Timestamp.valueOf("2026-01-02 03:04:05"));
        this.userInfos.insert(info);

        this.anna = this.users.insert(entity("anna@example.com", "anna",
                this.authenticationUtil.createNewPassword("anna-dev"), FakeUserRoleRepository.WRITER, info.getId()));
    }

    private static UserEntity entity(String email, String login, String hash, long roleId, Long userInfoId) {
        UserEntity entity = new UserEntity();
        entity.setEmail(email);
        entity.setLogin(login);
        entity.setPasswordHash(hash);
        entity.setUserRoleId(roleId);
        entity.setUserInfoId(userInfoId);
        return entity;
    }

    @Test
    void testRegisterCreatesUserWithRoleUserAndRegistrationDate() throws Exception {
        User user = this.service.register("boris@example.com", "boris", "boris-dev");

        assertNotEquals(0, user.getId());
        assertEquals("boris", user.getLogin());
        assertEquals("boris@example.com", user.getEmail());
        assertEquals("user", user.getUserRole());
        assertNotNull(user.getUserInfo().getRegisteredAt());

        UserEntity stored = this.users.find(user.getId()).get();
        assertEquals("boris", stored.getLogin());
        assertEquals(FakeUserRoleRepository.USER, stored.getUserRoleId());
        assertEquals(user.getUserInfo().getId(), (long) stored.getUserInfoId());
        assertTrue(this.userInfos.find(stored.getUserInfoId()).isPresent());
        // both rows in one transaction (UserServiceImplIT shows the rollback on MySQL)
        assertEquals(1, this.transactions.calls());
    }

    @Test
    void testGetAccountGivesIdLoginRoleAndAStampThatChangesWithThePassword() throws Exception {
        Account account = this.service.getAccount(this.anna.getId()).get();

        assertEquals(this.anna.getId(), account.getId());
        assertEquals("anna", account.getLogin());
        assertEquals("writer", account.getRole());
        assertEquals(32, account.getPasswordStamp().length());
        assertFalse(account.getPasswordStamp().contains(this.anna.getPasswordHash()));
        assertEquals(account.getPasswordStamp(), this.service.getAccount(this.anna.getId()).get().getPasswordStamp());

        User user = new User();
        user.setId(this.anna.getId());
        this.service.changePassword(user, "anna-dev");

        assertNotEquals(account.getPasswordStamp(), this.service.getAccount(this.anna.getId()).get().getPasswordStamp());
        assertFalse(this.service.getAccount(999).isPresent());
    }

    @Test
    void testRegisterStoresBcryptHashNotThePassword() throws Exception {
        User user = this.service.register("boris@example.com", "boris", "boris-dev");

        String hash = this.users.find(user.getId()).get().getPasswordHash();
        assertTrue(hash.startsWith("$2a$10$"), hash);
        assertFalse(hash.contains("boris-dev"));
    }

    @Test
    void testRegisteredUserCanLogIn() throws Exception {
        this.service.register("boris@example.com", "Борис", "пароль");

        Optional<User> user = this.service.authenticate("boris@example.com", "пароль");

        assertTrue(user.isPresent());
        assertEquals("Борис", user.get().getLogin());
    }

    @Test
    void testRegisterRejectsTakenLoginAndStoresNothing() {
        assertThrows(LoginTakenException.class,
                () -> this.service.register("other@example.com", "anna", "secret"));

        assertEquals(1, this.users.rows().size());
        assertEquals(1, this.userInfos.rows().size());
    }

    @Test
    void testRegisterRejectsTakenEmailAndStoresNothing() {
        assertThrows(EmailTakenException.class,
                () -> this.service.register("anna@example.com", "someoneelse", "secret"));

        assertEquals(1, this.users.rows().size());
        assertEquals(1, this.userInfos.rows().size());
    }

    @Test
    void testRegisterRejectsInvalidInputAndStoresNothing() {
        assertThrows(ValidationException.class, () -> this.service.register("not-an-email", "boris", "secret"));
        assertThrows(ValidationException.class, () -> this.service.register(null, "boris", "secret"));
        assertThrows(ValidationException.class, () -> this.service.register("boris@example.com", "", "secret"));
        assertThrows(ValidationException.class, () -> this.service.register("boris@example.com", " anna", "secret"));
        assertThrows(ValidationException.class, () -> this.service.register("boris@example.com", "boris", ""));
        assertThrows(ValidationException.class, () -> this.service.register("boris@example.com", "boris", null));

        assertEquals(1, this.users.rows().size());
        assertEquals(1, this.userInfos.rows().size());
    }

    @Test
    void testAuthenticateAcceptsRightPassword() throws Exception {
        Optional<User> user = this.service.authenticate("anna@example.com", "anna-dev");

        assertTrue(user.isPresent());
        assertEquals("anna", user.get().getLogin());
        assertEquals("writer", user.get().getUserRole());
        assertEquals("Anna", user.get().getUserInfo().getName());
    }

    @Test
    void testAuthenticateRejectsWrongPassword() throws Exception {
        assertFalse(this.service.authenticate("anna@example.com", "Anna-dev").isPresent());
        assertFalse(this.service.authenticate("anna@example.com", "anna").isPresent());
    }

    @Test
    void testAuthenticateRejectsUnknownEmail() throws Exception {
        assertFalse(this.service.authenticate("nobody@example.com", "anna-dev").isPresent());
    }

    @Test
    void testAuthenticateTreatsMalformedStoredHashAsFailure() throws Exception {
        // a plain-text password, as the original seed data stored it
        this.users.insert(entity("old@example.com", "old", "a23er54", FakeUserRoleRepository.USER, null));

        assertFalse(this.service.authenticate("old@example.com", "a23er54").isPresent());
    }

    @Test
    void testAuthenticateRejectsMalformedInputAsInvalid() {
        assertThrows(ValidationException.class, () -> this.service.authenticate("anna", "anna-dev"));
        assertThrows(ValidationException.class, () -> this.service.authenticate("anna@example.com", ""));
    }

    @Test
    void testGetByLoginReturnsProfileWithInfoAndRole() throws Exception {
        User user = this.service.getByLogin("anna").get();

        assertEquals(this.anna.getId(), user.getId());
        assertEquals("anna@example.com", user.getEmail());
        assertEquals("writer", user.getUserRole());
        assertEquals("Anna", user.getUserInfo().getName());
        assertEquals(Timestamp.valueOf("2026-01-02 03:04:05"), user.getUserInfo().getRegisteredAt());
    }

    @Test
    void testGetByLoginOfUserWithoutInfoRowHasNoInfo() throws Exception {
        // u_ui_id is NULL for the seeded admin
        this.users.insert(entity("admin@example.com", "admin", "x", FakeUserRoleRepository.ADMIN, null));

        User user = this.service.getByLogin("admin").get();

        assertEquals("admin", user.getUserRole());
        assertNull(user.getUserInfo());
    }

    @Test
    void testGetByLoginOfUnknownUserGivesEmpty() throws Exception {
        assertFalse(this.service.getByLogin("nobody").isPresent());
        assertFalse(this.service.getByLogin("Anna").isPresent());
    }

    @Test
    void testGetByLoginRejectsInvalidLogin() {
        assertThrows(ValidationException.class, () -> this.service.getByLogin(null));
        assertThrows(ValidationException.class, () -> this.service.getByLogin(""));
    }

    @Test
    void testGetByEmailFindsUserOrGivesEmpty() throws Exception {
        assertEquals("anna", this.service.getByEmail("anna@example.com").get().getLogin());
        assertFalse(this.service.getByEmail("nobody@example.com").isPresent());
    }

    @Test
    void testUserViewModelCarriesNoPasswordHash() throws Exception {
        for (Field field : User.class.getDeclaredFields()) {
            String name = field.getName().toLowerCase(Locale.ROOT);
            assertFalse(name.contains("hash") || name.contains("password"), field.getName());
        }

        String hash = this.anna.getPasswordHash();
        assertFalse(this.service.getByLogin("anna").get().toString().contains(hash));
        assertFalse(this.service.authenticate("anna@example.com", "anna-dev").get().toString().contains(hash));
        assertFalse(this.anna.toString().contains(hash));
    }

    /**
     * Anna as an edit form would send her: a new User with a new UserInfo, so that changing them
     * does not change the objects the fake repositories store
     */
    private User annaView() throws Exception {
        User stored = this.service.getByLogin("anna").get();
        User user = new User();
        user.setId(stored.getId());
        user.setEmail(stored.getEmail());
        user.setLogin(stored.getLogin());
        user.setUserRole(stored.getUserRole());
        UserInfo info = new UserInfo();
        info.setId(stored.getUserInfo().getId());
        info.setName(stored.getUserInfo().getName());
        info.setSurname(stored.getUserInfo().getSurname());
        info.setRegisteredAt(stored.getUserInfo().getRegisteredAt());
        user.setUserInfo(info);
        return user;
    }

    @Test
    void testUpdateChangesEmailLoginRoleAndNameButKeepsHashAndRegistrationDate() throws Exception {
        String hash = this.anna.getPasswordHash();
        User user = annaView();
        user.setEmail("anna.k@example.com");
        user.setLogin("annak");
        user.setUserRole("admin");
        user.getUserInfo().setName("Anna");
        user.getUserInfo().setSurname("Karenina");
        user.getUserInfo().setRegisteredAt(null);

        this.service.update(user);

        UserEntity stored = this.users.find(this.anna.getId()).get();
        assertEquals("anna.k@example.com", stored.getEmail());
        assertEquals("annak", stored.getLogin());
        assertEquals(FakeUserRoleRepository.ADMIN, stored.getUserRoleId());
        assertEquals(hash, stored.getPasswordHash());
        UserInfo info = this.userInfos.find(stored.getUserInfoId()).get();
        assertEquals("Karenina", info.getSurname());
        assertEquals(Timestamp.valueOf("2026-01-02 03:04:05"), info.getRegisteredAt());
        assertEquals(1, this.transactions.calls());
        assertTrue(this.service.authenticate("anna.k@example.com", "anna-dev").isPresent());
    }

    @Test
    void testUpdateWritesOnlyTheUsersOwnInfoRow() throws Exception {
        UserInfo other = new UserInfo();
        other.setName("Boris");
        this.userInfos.insert(other);
        User user = annaView();
        user.getUserInfo().setId(other.getId());
        user.getUserInfo().setName("Hacked");

        this.service.update(user);

        assertEquals("Boris", this.userInfos.find(other.getId()).get().getName());
        assertEquals("Hacked", this.userInfos.find(this.anna.getUserInfoId()).get().getName());
    }

    @Test
    void testUpdateCreatesAnInfoRowForAUserWithoutOne() throws Exception {
        UserEntity admin = this.users.insert(entity("admin@example.com", "admin", "x", FakeUserRoleRepository.ADMIN,
                null));
        User user = this.service.getByLogin("admin").get();
        UserInfo info = new UserInfo();
        info.setName("Site");
        user.setUserInfo(info);

        this.service.update(user);

        Long infoId = this.users.find(admin.getId()).get().getUserInfoId();
        assertEquals("Site", this.userInfos.find(infoId).get().getName());
        assertNotNull(this.userInfos.find(infoId).get().getRegisteredAt());
    }

    @Test
    void testUpdateOfLoginRenamesTheUsersComments() throws Exception {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setUserLogin("anna");
        comment.setText("mine");
        this.comments.insert(comment);
        User user = annaView();
        user.setLogin("annak");

        this.service.update(user);

        assertEquals("annak", this.comments.rows().get(0).getUserLogin());
    }

    @Test
    void testUpdateRejectsTakenLoginOrEmailOfAnotherUser() throws Exception {
        this.service.register("boris@example.com", "boris", "boris-dev");
        User login = annaView();
        login.setLogin("boris");
        User email = annaView();
        email.setEmail("boris@example.com");

        assertThrows(LoginTakenException.class, () -> this.service.update(login));
        assertThrows(EmailTakenException.class, () -> this.service.update(email));
        assertEquals("anna", this.users.find(this.anna.getId()).get().getLogin());
    }

    @Test
    void testUpdateKeepingOwnLoginAndEmailIsAllowed() throws Exception {
        User user = annaView();
        user.getUserInfo().setName("Anya");

        this.service.update(user);

        assertEquals("Anya", this.service.getByLogin("anna").get().getUserInfo().getName());
    }

    @Test
    void testUpdateRejectsInvalidInput() throws Exception {
        assertThrows(ValidationException.class, () -> this.service.update(null));
        User user = annaView();
        user.setEmail("not-an-email");
        assertThrows(ValidationException.class, () -> this.service.update(user));
        assertEquals("anna@example.com", this.users.find(this.anna.getId()).get().getEmail());
    }

    @Test
    void testChangePasswordReplacesTheHashOnly() throws Exception {
        String oldHash = this.anna.getPasswordHash();

        this.service.changePassword(annaView(), "new-secret");

        UserEntity stored = this.users.find(this.anna.getId()).get();
        assertNotEquals(oldHash, stored.getPasswordHash());
        assertEquals("anna", stored.getLogin());
        assertEquals(FakeUserRoleRepository.WRITER, stored.getUserRoleId());
        assertFalse(this.service.authenticate("anna@example.com", "anna-dev").isPresent());
        assertTrue(this.service.authenticate("anna@example.com", "new-secret").isPresent());
    }

    @Test
    void testChangePasswordRejectsEmptyPassword() throws Exception {
        assertThrows(ValidationException.class, () -> this.service.changePassword(annaView(), ""));
        assertTrue(this.service.authenticate("anna@example.com", "anna-dev").isPresent());
    }

    @Test
    void testDeleteRemovesUserWithoutContentAndTheirInfoRow() throws Exception {
        User boris = this.service.register("boris@example.com", "boris", "boris-dev");

        this.service.delete(boris);

        assertFalse(this.users.find(boris.getId()).isPresent());
        assertFalse(this.userInfos.find(boris.getUserInfo().getId()).isPresent());
        assertTrue(this.users.find(this.anna.getId()).isPresent());
    }

    @Test
    void testDeleteRefusesUserWithPosts() throws Exception {
        PostEntity post = new PostEntity();
        post.setUserId(this.anna.getId());
        post.setSlug("pools");
        post.setCreatedAt(Timestamp.valueOf("2026-01-03 10:00:00"));
        this.posts.insert(post);

        assertThrows(UserHasContentException.class, () -> this.service.delete(annaView()));
        assertTrue(this.users.find(this.anna.getId()).isPresent());
        assertTrue(this.userInfos.find(this.anna.getUserInfoId()).isPresent());
    }

    @Test
    void testDeleteRefusesUserWithComments() throws Exception {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setUserLogin("anna");
        comment.setText("mine");
        this.comments.insert(comment);

        assertThrows(UserHasContentException.class, () -> this.service.delete(annaView()));
        assertTrue(this.users.find(this.anna.getId()).isPresent());
    }

    // profile settings (U7)

    @Test
    void testUpdateProfileSetsNameAndSurnameAndNothingElse() throws Exception {
        String hash = this.anna.getPasswordHash();

        this.service.updateProfile(this.anna.getId(), "  Анна ", "Каренина");

        UserInfo info = this.userInfos.find(this.anna.getUserInfoId()).get();
        assertEquals("Анна", info.getName());
        assertEquals("Каренина", info.getSurname());
        assertEquals(Timestamp.valueOf("2026-01-02 03:04:05"), info.getRegisteredAt());
        assertEquals("anna", this.anna.getLogin());
        assertEquals(hash, this.anna.getPasswordHash());
        assertEquals(FakeUserRoleRepository.WRITER, this.anna.getUserRoleId());
    }

    @Test
    void testUpdateProfileStoresBlankValuesAsNone() throws Exception {
        this.service.updateProfile(this.anna.getId(), " ", null);

        UserInfo info = this.userInfos.find(this.anna.getUserInfoId()).get();
        assertNull(info.getName());
        assertNull(info.getSurname());
    }

    @Test
    void testUpdateProfileCreatesAnInfoRowForAUserWithoutOne() throws Exception {
        UserEntity boris = this.users.insert(entity("boris@example.com", "boris", "x", FakeUserRoleRepository.USER, null));

        this.service.updateProfile(boris.getId(), "Boris", "Godunov");

        assertNotNull(boris.getUserInfoId());
        assertEquals("Godunov", this.userInfos.find(boris.getUserInfoId()).get().getSurname());
        assertNotNull(this.userInfos.find(boris.getUserInfoId()).get().getRegisteredAt());
    }

    @Test
    void testUpdateProfileRejectsTooLongOrControlCharactersAndChangesNothing() {
        String fiftyOne = new String(new char[51]).replace('\0', 'x');
        assertThrows(ValidationException.class, () -> this.service.updateProfile(this.anna.getId(), fiftyOne, null));
        assertThrows(ValidationException.class, () -> this.service.updateProfile(this.anna.getId(), "An\nna", null));
        assertThrows(ValidationException.class, () -> this.service.updateProfile(0, "Anna", null));
        assertEquals("Anna", this.userInfos.rows().get(0).getName());
    }

    @Test
    void testChangeAccountNeedsTheCurrentPassword() throws Exception {
        assertThrows(WrongPasswordException.class,
                () -> this.service.changeAccount(this.anna.getId(), "wrong", "new@example.com", "annak"));
        assertThrows(WrongPasswordException.class,
                () -> this.service.changeAccount(this.anna.getId(), null, "new@example.com", "annak"));
        assertEquals("anna@example.com", this.anna.getEmail());
        assertEquals("anna", this.anna.getLogin());
    }

    @Test
    void testChangeAccountChangesEmailAndLoginAndRenamesTheComments() throws Exception {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setUserLogin("anna");
        comment.setText("mine");
        this.comments.insert(comment);

        this.service.changeAccount(this.anna.getId(), "anna-dev", "anna.k@example.com", "annak");

        assertEquals("anna.k@example.com", this.anna.getEmail());
        assertEquals("annak", this.anna.getLogin());
        assertEquals("annak", comment.getUserLogin());
        assertEquals(FakeUserRoleRepository.WRITER, this.anna.getUserRoleId());
        assertTrue(this.service.authenticate("anna.k@example.com", "anna-dev").isPresent());
    }

    @Test
    void testChangeAccountRefusesTakenOrInvalidValues() throws Exception {
        this.users.insert(entity("boris@example.com", "boris", "x", FakeUserRoleRepository.USER, null));

        assertThrows(EmailTakenException.class,
                () -> this.service.changeAccount(this.anna.getId(), "anna-dev", "boris@example.com", "anna"));
        assertThrows(LoginTakenException.class,
                () -> this.service.changeAccount(this.anna.getId(), "anna-dev", "anna@example.com", "boris"));
        assertThrows(ValidationException.class,
                () -> this.service.changeAccount(this.anna.getId(), "anna-dev", "not an email", "anna"));
        assertThrows(ValidationException.class,
                () -> this.service.changeAccount(this.anna.getId(), "anna-dev", "anna@example.com", " anna"));
        assertEquals("anna", this.anna.getLogin());
    }

    @Test
    void testChangePasswordWithTheCurrentOneSetsTheNewOne() throws Exception {
        this.service.changePassword(this.anna.getId(), "anna-dev", "новый пароль");

        assertFalse(this.service.authenticate("anna@example.com", "anna-dev").isPresent());
        assertTrue(this.service.authenticate("anna@example.com", "новый пароль").isPresent());
    }

    @Test
    void testChangePasswordRefusesAWrongCurrentPasswordOrAnEmptyNewOne() throws Exception {
        String hash = this.anna.getPasswordHash();

        assertThrows(WrongPasswordException.class,
                () -> this.service.changePassword(this.anna.getId(), "anna-de", "secret"));
        assertThrows(ValidationException.class, () -> this.service.changePassword(this.anna.getId(), "anna-dev", ""));
        assertThrows(ValidationException.class, () -> this.service.changePassword(this.anna.getId(), "anna-dev", null));

        assertEquals(hash, this.anna.getPasswordHash());
    }

    // the admin's list of users (U9)

    @Test
    void testGetPageListsUsersInIdOrderWithRoleDateAndCounts() throws Exception {
        this.users.withInfos(this.userInfos);
        UserEntity boris = this.users.insert(entity("boris@example.com", "boris", "x", FakeUserRoleRepository.USER, null));
        PostCommentEntity comment = new PostCommentEntity();
        comment.setUserLogin("boris");
        comment.setText("hi");
        this.comments.insert(comment);
        PostEntity post = new PostEntity();
        post.setUserId(this.anna.getId());
        this.posts.insert(post);

        Page<UserSummary> page = this.service.getPage(1).get();

        assertEquals(2, page.getTotal());
        UserSummary first = page.getItems().get(0);
        assertEquals("anna", first.getLogin());
        assertEquals("writer", first.getRole());
        assertEquals(Timestamp.valueOf("2026-01-02 03:04:05"), first.getRegisteredAt());
        assertEquals(1, first.getPosts());
        assertEquals(0, first.getComments());
        UserSummary second = page.getItems().get(1);
        assertEquals(boris.getId(), second.getId());
        assertEquals("user", second.getRole());
        assertNull(second.getRegisteredAt());
        assertEquals(1, second.getComments());
        assertFalse(second.isWithoutContent());
    }

    @Test
    void testGetPageHasTenUsersAPageAndNoPagePastTheLast() throws Exception {
        for (int i = 0; i < 10; i++) {
            this.users.insert(entity("u" + i + "@example.com", "u" + i, "x", FakeUserRoleRepository.USER, null));
        }

        assertEquals(10, this.service.getPage(1).get().getItems().size());
        assertEquals(1, this.service.getPage(2).get().getItems().size());
        assertFalse(this.service.getPage(3).isPresent());
        assertFalse(this.service.getPage(0).isPresent());
    }

    // roles (U9)

    private UserEntity admin(String login) {
        return this.users.insert(entity(login + "@example.com", login, "x", FakeUserRoleRepository.ADMIN, null));
    }

    @Test
    void testChangeRolePromotesAndDemotesAndGivesTheLogin() throws Exception {
        UserEntity root = admin("root");
        UserEntity carl = this.users.insert(entity("carl@example.com", "carl", "x", FakeUserRoleRepository.USER, null));

        assertEquals(Optional.of("carl"), this.service.changeRole(root.getId(), carl.getId(), "writer"));
        assertEquals(FakeUserRoleRepository.WRITER, carl.getUserRoleId());
        this.service.changeRole(root.getId(), carl.getId(), "admin");
        assertEquals(FakeUserRoleRepository.ADMIN, carl.getUserRoleId());
        this.service.changeRole(root.getId(), carl.getId(), "user");
        assertEquals(FakeUserRoleRepository.USER, carl.getUserRoleId());
        assertEquals("carl", this.service.getAccount(carl.getId()).get().getLogin());
    }

    @Test
    void testAnAdminCannotDemoteThemselvesEvenWithAnotherAdmin() throws Exception {
        UserEntity root = admin("root");
        admin("second");

        RoleChangeRefusedException refused = assertThrows(RoleChangeRefusedException.class,
                () -> this.service.changeRole(root.getId(), root.getId(), "writer"));

        assertEquals(RoleChangeRefusedException.Reason.OWN_ROLE, refused.getReason());
        assertEquals(FakeUserRoleRepository.ADMIN, root.getUserRoleId());
        // keeping one's own role is no change
        assertEquals(Optional.of("root"), this.service.changeRole(root.getId(), root.getId(), "admin"));
    }

    @Test
    void testTheLastAdminCannotBeDemoted() throws Exception {
        UserEntity root = admin("root");
        UserEntity second = admin("second");
        this.service.changeRole(root.getId(), second.getId(), "writer");

        // second, no longer an admin, is not counted; root alone is left. The access rule keeps
        // non-admins out of changeRole, so only a stale request could try this; it is refused anyway.
        RoleChangeRefusedException refused = assertThrows(RoleChangeRefusedException.class,
                () -> this.service.changeRole(second.getId(), root.getId(), "user"));

        assertEquals(RoleChangeRefusedException.Reason.LAST_ADMIN, refused.getReason());
        assertEquals(FakeUserRoleRepository.ADMIN, root.getUserRoleId());
    }

    @Test
    void testAnotherAdminCanBeDemotedWhileOneIsLeft() throws Exception {
        UserEntity root = admin("root");
        UserEntity second = admin("second");

        this.service.changeRole(root.getId(), second.getId(), "user");

        assertEquals(FakeUserRoleRepository.USER, second.getUserRoleId());
    }

    @Test
    void testChangeRoleOfAnUnknownUserOrToAnUnknownRole() throws Exception {
        UserEntity root = admin("root");

        assertFalse(this.service.changeRole(root.getId(), 999, "writer").isPresent());
        assertThrows(ValidationException.class, () -> this.service.changeRole(root.getId(), this.anna.getId(), "owner"));
        assertThrows(ValidationException.class, () -> this.service.changeRole(root.getId(), this.anna.getId(), null));
        assertThrows(ValidationException.class, () -> this.service.changeRole(root.getId(), 0, "user"));
        assertEquals(FakeUserRoleRepository.WRITER, this.anna.getUserRoleId());
    }

}
