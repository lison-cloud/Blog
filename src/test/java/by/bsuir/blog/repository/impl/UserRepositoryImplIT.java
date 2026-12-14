package by.bsuir.blog.repository.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;

/** {@link UserRepositoryImpl} and {@link UserInfoRepositoryImpl} on MySQL, starting from create.sql's seed */
class UserRepositoryImplIT {

    private IntegrationDatabase db;
    private UserRepository users;
    private UserInfoRepository userInfos;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.users = new UserRepositoryImpl(this.db.entityManager(), this.db.metadata());
        this.userInfos = new UserInfoRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private static UserEntity user(String login, Long userInfoId) {
        UserEntity user = new UserEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        user.setPasswordHash("$2a$10$3krCTtQK4QKtKGz5pEy8/uLkKpvdDxsgInB1B0bMfleCspDwtNQq2");
        user.setUserRoleId(3);
        user.setUserInfoId(userInfoId);
        return user;
    }

    @Test
    void testGetByLoginAndEmailFindSeededUser() throws Exception {
        UserEntity writer = this.users.getByLogin("writer").get();

        assertEquals(2, writer.getId());
        assertEquals("writer@example.com", writer.getEmail());
        assertEquals(2, writer.getUserRoleId());
        assertEquals(Long.valueOf(2), writer.getUserInfoId());
        assertTrue(writer.getPasswordHash().startsWith("$2a$10$"));
        assertEquals(2, this.users.getByEmail("writer@example.com").get().getId());
    }

    @Test
    void testLoginAndEmailAreComparedWithoutCase() throws Exception {
        // what FakeUserRepository imitates (review H8)
        assertEquals(2, this.users.getByLogin("WRITER").get().getId());
        assertEquals(2, this.users.getByEmail("Writer@Example.com").get().getId());
        UserEntity sameLogin = user("Writer", null);
        UserEntity sameEmail = user("someone", null);
        sameEmail.setEmail("WRITER@example.com");

        assertThrows(DuplicateKeyException.class, () -> this.users.add(sameLogin));
        assertThrows(DuplicateKeyException.class, () -> this.users.add(sameEmail));
    }

    @Test
    void testUnknownLoginOrEmailGivesEmpty() throws Exception {
        assertFalse(this.users.getByLogin("nobody").isPresent());
        assertFalse(this.users.getByEmail("nobody@example.com").isPresent());
    }

    @Test
    void testGetAllListsTheSeededUsers() throws Exception {
        assertEquals(6, this.users.getAll().size());
    }

    @Test
    void testAddStoresUserWithItsInfoRow() throws Exception {
        UserInfo info = new UserInfo();
        info.setName("Борис");
        info.setRegisteredAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        long infoId = this.userInfos.add(info);

        long id = this.users.add(user("boris", infoId));

        assertNotEquals(0, id);
        UserEntity stored = this.users.find(id).get();
        assertEquals("boris", stored.getLogin());
        assertEquals(Long.valueOf(infoId), stored.getUserInfoId());
        UserInfo storedInfo = this.userInfos.find(infoId).get();
        assertEquals("Борис", storedInfo.getName());
        assertNull(storedInfo.getSurname());
        assertEquals(Timestamp.valueOf("2026-11-20 10:00:00"), storedInfo.getRegisteredAt());
    }

    @Test
    void testAddKeepsANullInfoId() throws Exception {
        long id = this.users.add(user("boris", null));

        assertNull(this.users.find(id).get().getUserInfoId());
    }

    @Test
    void testAddRejectsTakenLogin() {
        assertThrows(RepositoryException.class, () -> this.users.add(user("writer", null)));
    }

    @Test
    void testUpdateWritesEveryColumnButTheId() throws Exception {
        UserEntity writer = this.users.getByLogin("writer").get();
        writer.setEmail("new@example.com");
        writer.setUserRoleId(1);

        this.users.update(writer);

        UserEntity stored = this.users.find(2).get();
        assertEquals("new@example.com", stored.getEmail());
        assertEquals(1, stored.getUserRoleId());
        assertEquals("writer", stored.getLogin());
        assertEquals(Long.valueOf(2), stored.getUserInfoId());
    }

    @Test
    void testUpdateOfUserInfoChangesThatRowOnly() throws Exception {
        UserInfo info = this.userInfos.find(3).get();
        info.setSurname("Ivanov");

        this.userInfos.update(info);

        assertEquals("Ivanov", this.userInfos.find(3).get().getSurname());
        assertEquals("Alexey", this.userInfos.find(3).get().getName());
        assertEquals("Fushiguro", this.userInfos.find(4).get().getSurname());
    }

    @Test
    void testRemoveDeletesUserWithoutContentThenItsInfoRow() throws Exception {
        UserInfo info = new UserInfo();
        info.setRegisteredAt(Timestamp.valueOf("2026-11-20 10:00:00"));
        long infoId = this.userInfos.add(info);
        long id = this.users.add(user("boris", infoId));

        this.users.removeById(id);
        this.userInfos.removeById(infoId);

        assertFalse(this.users.find(id).isPresent());
        assertFalse(this.userInfos.find(infoId).isPresent());
        assertEquals(6, this.users.getAll().size());
    }

    @Test
    void testRemoveOfUserWithPostsIsRefusedByTheForeignKey() throws Exception {
        assertThrows(RepositoryException.class, () -> this.users.removeById(2));
        assertTrue(this.users.find(2).isPresent());
    }

    @Test
    void testGetAccountReadsLoginHashAndRoleNameInOneStatement() throws Exception {
        this.db.statements();

        AccountRow admin = this.users.getAccount(1).get();
        AccountRow andrey = this.users.getAccount(6).get();

        assertEquals(2, this.db.statements());
        assertEquals("admin", admin.getLogin());
        assertEquals("admin", admin.getRole());
        assertTrue(admin.getPasswordHash().startsWith("$2a$10$"));
        assertEquals("Andrey2008", andrey.getLogin());
        assertEquals("user", andrey.getRole());
        assertFalse(this.users.getAccount(99).isPresent());
    }

    @Test
    void testGetPageReadsUsersWithRoleDateAndCountsInOneStatement() throws Exception {
        this.db.statements();

        List<UserSummary> page = this.users.getPage(0, 10);

        assertEquals(1, this.db.statements());
        assertEquals(6, this.users.count());
        assertEquals(Arrays.asList("admin", "writer", "alexey", "fushiguro", "designer", "Andrey2008"),
                page.stream().map(UserSummary::getLogin).collect(Collectors.toList()));
        UserSummary writer = page.get(1);
        assertEquals("writer@example.com", writer.getEmail());
        assertEquals("writer", writer.getRole());
        assertEquals(Timestamp.valueOf("2014-06-15 12:00:00"), writer.getRegisteredAt());
        assertEquals(1, writer.getPosts());
        assertEquals(1, writer.getComments());
        UserSummary andrey = page.get(5);
        assertEquals("user", andrey.getRole());
        assertEquals(0, andrey.getPosts());
        assertEquals(2, andrey.getComments());
        assertEquals(Arrays.asList("designer", "Andrey2008"),
                this.users.getPage(4, 10).stream().map(UserSummary::getLogin).collect(Collectors.toList()));
    }

}
