package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.impl.PostCommentRepositoryImpl;
import by.bsuir.blog.repository.impl.PostRepositoryImpl;
import by.bsuir.blog.repository.impl.TransactionsImpl;
import by.bsuir.blog.repository.impl.UserInfoRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRepositoryImpl;
import by.bsuir.blog.repository.impl.UserRoleRepositoryImpl;
import by.bsuir.blog.repository.impl.WriterRequestRepositoryImpl;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.exception.WriterRequestRefusedException;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

/**
 * {@link WriterRequestServiceImpl} on the real repositories and MySQL (S15). The seed's only member
 * with the role user is Andrey2008 (6), who has two comments and no posts.
 */
class WriterRequestServiceImplIT {

    private static final long ANDREY = 6;
    private static final String COUNT_REQUESTS = "SELECT COUNT(*) FROM blog.writer_request";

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

    private WriterRequestService service() {
        return new WriterRequestServiceImpl(new WriterRequestRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                users(), new UserRoleRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new TransactionsImpl(this.db.entityManagerFactory().transactionManager()), Clock.systemUTC());
    }

    private UserService userService() {
        return new UserServiceImpl(users(), new UserRoleRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new UserInfoRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new PostRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new PostCommentRepositoryImpl(this.db.entityManager(), this.db.metadata()),
                new AuthenticationUtilImpl(), new TransactionsImpl(this.db.entityManagerFactory().transactionManager()));
    }

    private String role(long userId) throws Exception {
        return userService().getAccount(userId).get().getRole();
    }

    @Test
    void testAMemberAsksAndAnAdminApprovesWhichMakesThemAWriter() throws Exception {
        WriterRequestService service = service();
        service.ask(ANDREY, "Я пишу о Linux и хочу публиковать статьи.");
        this.db.statements();

        Page<WriterRequest> waiting = service.getWaiting(1).get();

        assertEquals(2, this.db.statements(), "the count and the page");
        WriterRequest listed = waiting.getItems().get(0);
        assertEquals("Andrey2008", listed.getUserLogin());
        assertEquals("Я пишу о Linux и хочу публиковать статьи.", listed.getNote());
        assertEquals(0, listed.getPosts());
        assertEquals(2, listed.getComments());
        assertTrue(listed.isWaiting());

        assertEquals("Andrey2008", service.approve(listed.getId()).get().getUserLogin());

        // the account the next request reads (AccountCheck) has the new role
        assertEquals("writer", role(ANDREY));
        WriterRequest latest = service.getLatest(ANDREY).get();
        assertTrue(latest.isApproved());
        assertTrue(latest.getDecidedAt() != null);
        assertTrue(service.getWaiting(1).get().getItems().isEmpty());
        assertFalse(service.approve(listed.getId()).isPresent(), "decided once");
    }

    @Test
    void testADeclinedMemberMayAskAgainButNeverTwiceAtOnce() throws Exception {
        WriterRequestService service = service();
        service.ask(ANDREY, "first");
        assertEquals(WriterRequestRefusedException.Reason.ALREADY_WAITING,
                assertThrows(WriterRequestRefusedException.class, () -> service.ask(ANDREY, "second")).getReason());

        long first = service.getLatest(ANDREY).get().getId();
        WriterRequest declined = service.decline(first, "Пока мало комментариев.").get();
        assertTrue(declined.isDeclined());
        assertEquals("Пока мало комментариев.", service.getLatest(ANDREY).get().getReason());
        assertEquals("user", role(ANDREY));

        service.ask(ANDREY, "again");
        assertEquals(2, this.db.count(COUNT_REQUESTS));
        assertEquals("again", service.getLatest(ANDREY).get().getNote());
        assertTrue(service.getLatest(ANDREY).get().isWaiting());
    }

    @Test
    void testWritersCannotAsk() {
        assertEquals(WriterRequestRefusedException.Reason.NOT_A_MEMBER,
                assertThrows(WriterRequestRefusedException.class, () -> service().ask(2, "x")).getReason());
        assertEquals(WriterRequestRefusedException.Reason.NOT_A_MEMBER,
                assertThrows(WriterRequestRefusedException.class, () -> service().ask(1, "x")).getReason());
    }

    /**
     * Two requests of the same member sent at the same moment: the lock of the member's row makes the
     * second wait for the first to commit, so it sees the waiting request and is refused
     */
    @Test
    void testTwoRequestsSentAtOnceStoreOne() throws Exception {
        WriterRequestService service = service();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> outcomes = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                String note = "at once " + i;
                Callable<String> ask = () -> {
                    start.await();
                    try {
                        service.ask(ANDREY, note);
                        return "stored";
                    } catch (WriterRequestRefusedException e) {
                        return e.getReason().name();
                    }
                };
                outcomes.add(threads.submit(ask));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> outcome : outcomes) {
                results.add(outcome.get(20, TimeUnit.SECONDS));
            }
            results.sort(null);
            assertEquals(Arrays.asList("ALREADY_WAITING", "stored"), results);
        } finally {
            threads.shutdownNow();
        }
        assertEquals(1, this.db.count(COUNT_REQUESTS));
    }

    /** A request is not content: a member with one is deleted, and the request with them */
    @Test
    void testDeletingAMemberDeletesTheirRequests() throws Exception {
        User boris = userService().register("boris@example.com", "boris", "boris-dev");
        service().ask(boris.getId(), "please");
        service().decline(service().getLatest(boris.getId()).get().getId(), null);
        service().ask(boris.getId(), "please, again");

        userService().delete(boris);

        assertEquals(0, this.db.count(COUNT_REQUESTS));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.user WHERE u_login = 'boris'"));
    }
}
