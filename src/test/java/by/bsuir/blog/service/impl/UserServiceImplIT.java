package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.repository.Failing;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.impl.CategoryRepositoryImpl;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.ReactionRepositoryImpl;
import by.bsuir.blog.repository.impl.TagRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.repository.impl.UserInfoRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRoleRepositoryImpl;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.PostService;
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

    private PostService posts() {
        PostCommentRepositoryImpl comments = new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata());
        return new PostServiceImpl(new PostRepositoryImpl(this.db.entityManager(), this.db.metadata()), users(),
                new CategoryRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new TagRepositoryImpl(this.db.entityManager(), this.db.metadata()), comments,
                new ReactionRepositoryImpl(this.db.entityManager(), this.db.metadata()), new PostCommentServiceImpl(comments),
                new TransactionsImpl(this.db.entityManagerFactory().transactionManager()), Clock.systemUTC());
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
    void testSettingsChangeNameLoginAndPasswordOnMySql() throws Exception {
        long id = service().getByLogin("Andrey2008").get().getId();

        service().updateProfile(id, "Андрей", "Петров", "Пишу о базах данных.");
        service().changeAccount(id, "Andrey2008-dev", "andrey@example.com", "Андрей");
        service().changePassword(id, "Andrey2008-dev", "новый пароль");

        User stored = service().getByLogin("андрей").get();
        assertEquals("Петров", stored.getUserInfo().getSurname());
        assertEquals("Пишу о базах данных.", stored.getUserInfo().getBio());
        assertEquals("user", stored.getUserRole());
        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_u_id = ?", id));
        assertTrue(service().authenticate("andrey@example.com", "новый пароль").isPresent());
        assertThrows(WrongPasswordException.class, () -> service().changePassword(id, "Andrey2008-dev", "x"));
    }

    @Test
    void testLoginChangeLeavesTheCommentsWithTheirAuthorUnderTheNewLogin() throws Exception {
        long id = service().getByLogin("Andrey2008").get().getId();
        PostCommentService comments = new PostCommentServiceImpl(
                new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()));

        service().changeAccount(id, "Andrey2008-dev", "andrey2008@example.com", "Andrey");

        assertEquals(2, this.db.count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_u_id = ?", id));
        PostComment comment = comments.getById(1).get();
        assertEquals("Andrey", comment.getUserLogin());
        assertEquals(id, comment.getUserId());
        assertTrue(new SessionUser(id, "Andrey", "user").mayDelete(comment.getUserId()));
        assertEquals(2, posts().getWithUserComment(id).size());
        // a user with comments is still not deleted
        assertThrows(UserHasContentException.class, () -> service().delete(service().getByLogin("Andrey").get()));
    }

    /**
     * Review G3: a comment request that read the session before a login change and stores its comment
     * after the change committed. It used to store the old login, which no user had; it now stores the
     * author's id, which the change does not touch.
     */
    @Test
    void testACommentStoredAfterALoginChangeStillBelongsToItsAuthor() throws Exception {
        SessionUser before = new SessionUser(6, "Andrey2008", "user");
        PostCommentService comments = new PostCommentServiceImpl(
                new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()));

        service().changeAccount(before.getId(), "Andrey2008-dev", "andrey2008@example.com", "Andrey");
        PostComment late = new PostComment();
        late.setUserId(before.getId());
        late.setText("sent while the login changed");
        // Andrey2008 (role user) has approved comments, so this one is approved too
        assertFalse(comments.save(late, 2, false));

        PostComment stored = comments.getPostComment(2).get(0);
        assertEquals("Andrey", stored.getUserLogin());
        assertTrue(new SessionUser(6, "Andrey", "user").mayDelete(stored.getUserId()));
        assertEquals(Arrays.asList(3L, 2L, 1L), posts().getWithUserComment(6).stream().map(Post::getId)
                .collect(Collectors.toList()));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.post_comment c LEFT JOIN blog.user u"
                + " ON u.u_id = c.pc_u_id WHERE u.u_id IS NULL"));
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
    void testDeletingAMemberRemovesTheirLikesAndBookmarksWithThem() throws Exception {
        User boris = service().register("boris@example.com", "boris", "boris-dev");
        ReactionRepositoryImpl reactions = new ReactionRepositoryImpl(this.db.entityManager(), this.db.metadata());
        reactions.addLike(3, boris.getId(), Timestamp.valueOf("2026-12-01 10:00:00"));
        reactions.addLike(3, 6, Timestamp.valueOf("2026-12-01 10:00:00"));
        reactions.addBookmark(3, boris.getId(), Timestamp.valueOf("2026-12-01 10:00:00"));

        // likes and bookmarks are no content: they do not keep a member, and go with the account (ON DELETE CASCADE)
        service().delete(boris);

        assertEquals(6, this.db.count(COUNT_USERS));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_like"));
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.post_like WHERE pl_u_id = 6"));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.bookmark"));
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
