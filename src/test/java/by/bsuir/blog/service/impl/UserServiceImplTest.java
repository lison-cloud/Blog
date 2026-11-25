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

import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeUserInfoRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.AuthenticationUtil;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

class UserServiceImplTest {

    private final AuthenticationUtil authenticationUtil = new AuthenticationUtilImpl();

    private final FakeUserRepository users = new FakeUserRepository();
    private final FakeUserInfoRepository userInfos = new FakeUserInfoRepository();

    private final UserService service = new UserServiceImpl(this.users, new FakeUserRoleRepository(),
            new UserInfoServiceImpl(this.userInfos), this.authenticationUtil);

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

}
