package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.repository.Failing;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.repository.impl.UserInfoRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRoleRepositoryImpl;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.UserHasContentException;
import by.bsuir.blog.service.exception.RoleChangeRefusedException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.WrongPasswordException;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

/** {@link UserServiceImpl} on the real repositories and MySQL: sign-up, profile changes and deletion */
class UserServiceImplIT {

    private static final String COUNT_INFOS = "SELECT COUNT(*) FROM blog.user_info";
    private static final String COUNT_USERS = "SELECT COUNT(*) FROM blog.user";

    private IntegrationDatabase db;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private UserRepository users() {
        return new UserRepositoryImpl(this.db.entityManager(), this.db.metadata());
    }

    private UserService service(UserRepository users) {
        return new UserServiceImpl(users, new UserRoleRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new UserInfoRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new PostRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new AuthenticationUtilImpl(), new TransactionsImpl(this.db.entityManagerFactory().transactionManager()));
    }

    private UserService service() {
        return service(users());
    }

    @Test
    void testRegisteredUserIsStoredWithInfoRowAndCanLogIn() throws Exception {
        User user = service().register("boris@example.com", "Борис", "пароль");

        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.user u JOIN blog.user_info ui ON u.u_ui_id = ui.ui_id"
                + " WHERE u.u_id = ? AND u.u_login = 'Борис' AND u.u_ur_id = 3", user.getId()));
        User loggedIn = service().authenticate("boris@example.com", "пароль").get();
        assertEquals("user", loggedIn.getUserRole());
        assertEquals(user.getUserInfo().getId(), loggedIn.getUserInfo().getId());
    }

    @Test
    void testSignUpThatFailsAfterTheInfoRowLeavesNoRowBehind() throws Exception {
        UserService failing = service(Failing.on(UserRepository.class, users(), "add", 1));

        assertThrows(UserServiceException.class, () -> failing.register("boris@example.com", "boris", "boris-dev"));

        assertEquals(6, this.db.count(COUNT_INFOS));
        assertEquals(6, this.db.count(COUNT_USERS));
    }

    @Test
    void testRegisterReportsTakenLogin() {
        assertThrows(LoginTakenException.class, () -> service().register("other@example.com", "writer", "x"));
    }

    @Test
    void testUpdateChangesProfileAndRenamesComments() throws Exception {
        User user = service().getByLogin("Andrey2008").get();
        user.setLogin("Andrey");
        user.getUserInfo().setSurname("Petrov");

        service().update(user);

        User stored = service().getByLogin("Andrey").get();
        assertEquals("Andrey", stored.getUserInfo().getName());
        assertEquals("Petrov", stored.getUserInfo().getSurname());
        assertEquals(Timestamp.valueOf("2014-08-01 20:00:00"), stored.getUserInfo().getRegisteredAt());
        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_u_login = 'Andrey'"));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_u_login = 'Andrey2008'"));
        assertTrue(service().authenticate("andrey2008@example.com", "Andrey2008-dev").isPresent());
    }

    @Test
    void testUpdateThatFailsLeavesInfoRowAndCommentsUnchanged() throws Exception {
        UserService failing = service(Failing.on(UserRepository.class, users(), "update", 1));
        User user = service().getByLogin("Andrey2008").get();
        user.setLogin("Andrey");
        user.getUserInfo().setSurname("Petrov");

        assertThrows(UserServiceException.class, () -> failing.update(user));

        UserInfo info = service().getByLogin("Andrey2008").get().getUserInfo();
        assertNull(info.getSurname());
        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_u_login = 'Andrey2008'"));
    }

    @Test
    void testSettingsChangeNameLoginAndPasswordOnMySql() throws Exception {
        long id = service().getByLogin("Andrey2008").get().getId();

        service().updateProfile(id, "Андрей", "Петров");
        service().changeAccount(id, "Andrey2008-dev", "andrey@example.com", "Андрей");
        service().changePassword(id, "Andrey2008-dev", "новый пароль");

        User stored = service().getByLogin("андрей").get();
        assertEquals("Петров", stored.getUserInfo().getSurname());
        assertEquals("user", stored.getUserRole());
        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_u_login = 'Андрей'"));
        assertTrue(service().authenticate("andrey@example.com", "новый пароль").isPresent());
        assertThrows(WrongPasswordException.class, () -> service().changePassword(id, "Andrey2008-dev", "x"));
    }

    @Test
    void testChangeAccountThatFailsAtTheCommentsLeavesTheLoginUnchanged() throws Exception {
        UserService failing = new UserServiceImpl(users(),
                new UserRoleRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new UserInfoRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new PostRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                Failing.on(PostCommentRepository.class,
                        new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()), "updateUserLogin", 1),
                new AuthenticationUtilImpl(), new TransactionsImpl(this.db.entityManagerFactory().transactionManager()));
        long id = service().getByLogin("Andrey2008").get().getId();

        assertThrows(UserServiceException.class,
                () -> failing.changeAccount(id, "Andrey2008-dev", "andrey@example.com", "Andrey"));

        assertTrue(service().getByLogin("Andrey2008").isPresent());
        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_u_login = 'Andrey2008'"));
    }

    @Test
    void testChangePasswordReplacesOnlyTheHash() throws Exception {
        User writer = service().getByLogin("writer").get();

        service().changePassword(writer, "new-secret");

        assertFalse(service().authenticate("writer@example.com", "writer-dev").isPresent());
        User loggedIn = service().authenticate("writer@example.com", "new-secret").get();
        assertEquals("writer", loggedIn.getUserRole());
        assertEquals("Just Writer", loggedIn.getUserInfo().getSurname());
    }

    @Test
    void testDeleteRemovesUserWithoutContentAndTheirInfoRow() throws Exception {
        User boris = service().register("boris@example.com", "boris", "boris-dev");

        service().delete(boris);

        assertEquals(6, this.db.count(COUNT_USERS));
        assertEquals(6, this.db.count(COUNT_INFOS));
    }

    @Test
    void testDeleteRefusesUsersWithPostsOrComments() throws Exception {
        assertThrows(UserHasContentException.class, () -> service().delete(service().getByLogin("writer").get()));
        assertThrows(UserHasContentException.class,
                () -> service().delete(service().getByLogin("Andrey2008").get()));

        assertEquals(6, this.db.count(COUNT_USERS));
        assertEquals(6, this.db.count(COUNT_INFOS));
    }

    @Test
    void testDeleteThatFailsAfterTheUserRowLeavesTheUser() throws Exception {
        User boris = service().register("boris@example.com", "boris", "boris-dev");
        // user_info's delete fails: the user's delete before it must be undone
        UserService failing = new UserServiceImpl(users(),
                new UserRoleRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                Failing.on(UserInfoRepository.class,
                        new UserInfoRepositoryImpl(this.db.entityManager(), this.db.metadata()), "removeById", 1),
                new PostRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new AuthenticationUtilImpl(), new TransactionsImpl(this.db.entityManagerFactory().transactionManager()));

        assertThrows(UserServiceException.class, () -> failing.delete(boris));

        assertTrue(service().getByLogin("boris").isPresent());
        assertEquals(7, this.db.count(COUNT_INFOS));
    }

    @Test
    void testRoleChangesAndTheLastAdminSafeguardOnMySql() throws Exception {
        long admin = 1;
        long writer = service().getByLogin("writer").get().getId();

        service().changeRole(admin, writer, "admin");
        assertEquals("admin", service().getAccount(writer).get().getRole());
        service().changeRole(writer, admin, "user");
        assertEquals("user", service().getAccount(admin).get().getRole());

        RoleChangeRefusedException refused = assertThrows(RoleChangeRefusedException.class,
                () -> service().changeRole(admin, writer, "writer"));
        assertEquals(RoleChangeRefusedException.Reason.LAST_ADMIN, refused.getReason());
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.user WHERE u_ur_id = 1"));
    }

    @Test
    void testTwoAdminsDemotingEachOtherAtOnceLeaveOneAdmin() throws Exception {
        long writer = service().getByLogin("writer").get().getId();
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                // admin (1) and writer are both admins; each demotes the other at the same moment
                service().changeRole(1, writer, "admin");
                service().changeRole(writer, 1, "admin");
                CountDownLatch start = new CountDownLatch(1);
                Future<?> first = threads.submit(() -> demote(start, 1, writer));
                Future<?> second = threads.submit(() -> demote(start, writer, 1));
                start.countDown();
                int refused = 0;
                for (Future<?> demotion : Arrays.asList(first, second)) {
                    try {
                        demotion.get(30, TimeUnit.SECONDS);
                    } catch (ExecutionException e) {
                        assertTrue(e.getCause() instanceof RoleChangeRefusedException, e.getCause().toString());
                        refused++;
                    }
                }
                assertEquals(1, refused, "round " + round);
                assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.user WHERE u_ur_id = 1"), "round " + round);
            }
        } finally {
            threads.shutdownNow();
        }
    }

    private Void demote(CountDownLatch start, long adminId, long userId) throws Exception {
        start.await();
        service().changeRole(adminId, userId, "writer");
        return null;
    }

}
