package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.SessionRecord;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.repository.impl.SessionRepositoryImpl;
import by.bsuir.blog.service.SessionService;

/** {@link SessionServiceImpl} and {@link SessionRepositoryImpl} on MySQL: the session store (C8) */
class SessionServiceImplIT {

    private static final String COUNT = "SELECT COUNT(*) FROM blog.http_session";

    private IntegrationDatabase db;
    private final MovingClock clock = new MovingClock(Instant.parse("2026-12-14T10:00:00.400Z"));
    private SessionService sessions;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.sessions = service(this.db);
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private SessionService service(IntegrationDatabase database) {
        return new SessionServiceImpl(new SessionRepositoryImpl(database.entityManager(), database.metadata()),
                this.clock, new SecureRandom(), Duration.ofMinutes(30));
    }

    @Test
    void testTheTableHoldsTheTokensSha256AndNeverTheToken() throws Exception {
        String token = this.sessions.newToken();

        this.sessions.create(token, "lang=ru&notice=success%2Cblog.saved%2C%25D0%259F%25D0%25BE%25D1%2581%25D1%2582");

        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.http_session WHERE hs_id = SHA2(?, 256)", token));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.http_session WHERE hs_id = ? OR hs_data LIKE ?",
                token, "%" + token + "%"));
        assertEquals("lang=ru&notice=success%2Cblog.saved%2C%25D0%259F%25D0%25BE%25D1%2581%25D1%2582",
                this.sessions.find(token).get().getData());
        assertEquals(1, this.db.count("SELECT COUNT(*) FROM blog.http_session WHERE hs_createdAt = ?"
                + " AND hs_expiresAt = ?", "2026-12-14 10:00:00", "2026-12-14 10:30:00"));
    }

    @Test
    void testCreatingCostsTwoStatementsAndFindingOne() throws Exception {
        String token = this.sessions.newToken();
        this.db.statements();

        this.sessions.create(token, "");
        assertEquals(2, this.db.statements(), "INSERT and the deletion of expired sessions");
        this.sessions.find(token);
        assertEquals(1, this.db.statements());
        this.sessions.find("not a token");
        assertEquals(0, this.db.statements());
    }

    @Test
    void testAnIdleSessionExpiresAndIsDeletedWhenAnotherIsCreated() throws Exception {
        String token = this.sessions.newToken();
        this.sessions.create(token, "lang=en");

        this.clock.advance(Duration.ofMinutes(29));
        assertTrue(this.sessions.find(token).isPresent());
        this.clock.advance(Duration.ofMinutes(1));
        assertFalse(this.sessions.find(token).isPresent());
        assertEquals(1, this.db.count(COUNT), "an expired row is not read, but still there");

        this.sessions.create(this.sessions.newToken(), "");
        assertEquals(1, this.db.count(COUNT));
        assertEquals(0, this.db.count("SELECT COUNT(*) FROM blog.http_session WHERE hs_id = SHA2(?, 256)", token));
    }

    @Test
    void testAtMostAHundredExpiredSessionsAreDeletedPerCreation() throws Exception {
        for (int i = 0; i < 120; i++) {
            this.sessions.create(this.sessions.newToken(), "");
        }
        this.clock.advance(Duration.ofHours(1));

        this.sessions.create(this.sessions.newToken(), "");
        assertEquals(120 + 1 - SessionService.EXPIRED_PER_CREATION, this.db.count(COUNT));
        this.sessions.create(this.sessions.newToken(), "");
        assertEquals(2, this.db.count(COUNT));
    }

    @Test
    void testTouchingMovesTheExpiryAtMostOnceAMinute() throws Exception {
        String token = this.sessions.newToken();
        SessionRecord created = this.sessions.create(token, "");

        this.clock.advance(Duration.ofSeconds(59));
        assertFalse(this.sessions.touchIfDue(token, created));
        this.clock.advance(Duration.ofMinutes(20));
        assertTrue(this.sessions.touchIfDue(token, created));

        this.clock.advance(Duration.ofMinutes(29));
        assertTrue(this.sessions.find(token).isPresent(), "alive 30 minutes after the touch, not the creation");
    }

    @Test
    void testAWriteChecksTheVersionSoAConcurrentOneIsNotLost() throws Exception {
        String token = this.sessions.newToken();
        this.sessions.create(token, "lang=en");
        // a second instance reads the same version
        try (IntegrationDatabase other = this.db.another()) {
            SessionService second = service(other);
            long version = second.find(token).get().getVersion();

            assertTrue(this.sessions.save(token, version, token, "lang=ru"));
            assertFalse(second.save(token, version, token, "lang=en&latest=x"));
            assertEquals("lang=ru", second.find(token).get().getData());
            assertEquals(version + 1, second.find(token).get().getVersion());
        }
    }

    @Test
    void testLogInMovesTheRowToTheNewTokenInOneStatement() throws Exception {
        String token = this.sessions.newToken();
        this.sessions.create(token, "csrf=a");
        String newToken = this.sessions.newToken();
        this.db.statements();

        assertTrue(this.sessions.save(token, 1, newToken, "account=2%2Cwriter%2Cwriter%2Cs&csrf=b"));

        assertEquals(1, this.db.statements());
        assertFalse(this.sessions.find(token).isPresent());
        assertEquals("account=2%2Cwriter%2Cwriter%2Cs&csrf=b", this.sessions.find(newToken).get().getData());
        assertEquals(1, this.db.count(COUNT));
    }

    @Test
    void testDeletingEndsTheSession() throws Exception {
        String token = this.sessions.newToken();
        this.sessions.create(token, "");

        this.sessions.delete(token);

        assertFalse(this.sessions.find(token).isPresent());
        assertEquals(0, this.db.count(COUNT));
    }

    @Test
    void testSessionsCreatedAtTheSameTimeByTwoInstancesAreAllStored() throws Exception {
        try (IntegrationDatabase other = this.db.another()) {
            List<SessionService> instances = List.of(this.sessions, service(other));
            Set<String> tokens = ConcurrentHashMap.newKeySet();
            ExecutorService threads = Executors.newFixedThreadPool(8);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> results = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                SessionService instance = instances.get(t % 2);
                results.add(threads.submit(() -> {
                    start.await();
                    for (int i = 0; i < 10; i++) {
                        String token = instance.newToken();
                        instance.create(token, "lang=ru");
                        tokens.add(token);
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> result : results) {
                result.get(30, TimeUnit.SECONDS);
            }
            threads.shutdown();

            assertEquals(80, tokens.size());
            assertEquals(80, this.db.count(COUNT));
            for (String token : tokens) {
                assertEquals("lang=ru", instances.get(1).find(token).get().getData());
            }
        }
    }
}
