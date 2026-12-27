package by.bsuir.blog.service.util.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import by.bsuir.blog.entities.UserEntity;

class AuthenticationUtilImplTest {

    private final AuthenticationUtilImpl util = new AuthenticationUtilImpl();

    private static UserEntity userWithHash(String hash) {
        UserEntity entity = new UserEntity();
        entity.setLogin("someone");
        entity.setPasswordHash(hash);
        return entity;
    }

    @Test
    void testCreateNewPasswordReturnsBcryptHashNotSalt() {
        String hash = this.util.createNewPassword("secret");

        assertTrue(hash.startsWith("$2a$10$"), hash);
        assertEquals(60, hash.length(), hash);
    }

    @Test
    void testCreateNewPasswordUsesFreshSalt() {
        assertNotEquals(this.util.createNewPassword("secret"), this.util.createNewPassword("secret"));
    }

    @Test
    void testAuthenticateAcceptsRightPassword() {
        UserEntity entity = userWithHash(this.util.createNewPassword("secret"));

        assertTrue(this.util.authenticate(entity, "secret"));
    }

    @Test
    void testAuthenticateAcceptsCyrillicPassword() {
        UserEntity entity = userWithHash(this.util.createNewPassword("пароль"));

        assertTrue(this.util.authenticate(entity, "пароль"));
        assertFalse(this.util.authenticate(entity, "парол"));
    }

    @Test
    void testAuthenticateRejectsWrongPassword() {
        UserEntity entity = userWithHash(this.util.createNewPassword("secret"));

        assertFalse(this.util.authenticate(entity, "Secret"));
        assertFalse(this.util.authenticate(entity, ""));
    }

    @Test
    void testAuthenticateRejectsNullPasswordOrHash() {
        assertFalse(this.util.authenticate(userWithHash(this.util.createNewPassword("secret")), null));
        assertFalse(this.util.authenticate(userWithHash(null), "secret"));
    }

    @Test
    void testAuthenticateMatchesSeededHash() {
        // admin / admin-dev from seed-dev.sql
        UserEntity entity = userWithHash("$2a$10$3krCTtQK4QKtKGz5pEy8/uLkKpvdDxsgInB1B0bMfleCspDwtNQq2");

        assertTrue(this.util.authenticate(entity, "admin-dev"));
        assertFalse(this.util.authenticate(entity, "a23er54"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "a23er54", // plain text, as the old seed stored it
            "$2a$10$pqnXp07g65DUV0Nvxn/J2O", // a bare salt, as the old sign-up stored it
            "$2a$10$",
            "$2a$10$abc",
            "$2",
            "$2a$99$pqnXp07g65DUV0Nvxn/J2O2039Dy7n6RFeVXjP9S5.A2r22KlqkOK",
            "$2a$1x$pqnXp07g65DUV0Nvxn/J2O2039Dy7n6RFeVXjP9S5.A2r22KlqkOK",
            "$2a$04$!!!!!!!!!!!!!!!!!!!!!!2039Dy7n6RFeVXjP9S5.A2r22KlqkOK",
            "$2b$04$pqnXp07g65DUV0Nvxn/J2O2039Dy7n6RFeVXjP9S5.A2r22KlqkOK", // jBCrypt 0.4 reads $2a$ only
            "$2y$04$pqnXp07g65DUV0Nvxn/J2O2039Dy7n6RFeVXjP9S5.A2r22KlqkOK" })
    void testAuthenticateTreatsMalformedHashAsFailure(String hash) {
        assertFalse(this.util.authenticate(userWithHash(hash), "a23er54"));
    }

}
