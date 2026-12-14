package by.bsuir.blog.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.SessionRecord;
import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.repository.FakeSessionRepository;
import by.bsuir.blog.repository.exception.SessionRepositoryException;
import by.bsuir.blog.service.SessionService;
import by.bsuir.blog.service.exception.SessionServiceException;

class SessionServiceImplTest {

    private static final Instant START = Instant.parse("2026-12-14T10:00:00.700Z");

    private final FakeSessionRepository repository = new FakeSessionRepository();
    private final MovingClock clock = new MovingClock(START);
    private final SessionService service = new SessionServiceImpl(this.repository, this.clock, new SecureRandom(),
            Duration.ofMinutes(30));

    @Test
    void testATokenIs32RandomBytesInBase64Url() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            String token = this.service.newToken();
            assertTrue(token.matches("[A-Za-z0-9_-]{43}"), token);
            assertTrue(this.service.isToken(token));
            tokens.add(token);
        }
        assertEquals(100, tokens.size());
    }

    @Test
    void testOnlyAWellFormedValueIsAToken() {
        assertFalse(this.service.isToken(null));
        assertFalse(this.service.isToken(""));
        assertFalse(this.service.isToken("A".repeat(42)));
        assertFalse(this.service.isToken("A".repeat(44)));
        assertFalse(this.service.isToken("A".repeat(42) + "="));
        assertFalse(this.service.isToken("A".repeat(42) + "/"));
    }

    @Test
    void testTheIdIsTheTokensSha256InHexadecimal() {
        // echo -n abc | sha256sum
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", this.service.id("abc"));
    }

    @Test
    void testASessionIsStoredUnderItsHashNeverItsToken() throws Exception {
        String token = this.service.newToken();

        SessionRecord created = this.service.create(token, "lang=ru");

        assertEquals(1, this.repository.size());
        assertFalse(this.repository.row(token).isPresent());
        SessionRow row = this.repository.row(this.service.id(token)).get();
        assertEquals("lang=ru", row.getData());
        assertEquals(1, row.getVersion());
        // whole seconds, as a DATETIME holds them
        assertEquals(Instant.parse("2026-12-14T10:00:00Z"), row.getCreatedAt().toInstant());
        assertEquals(Instant.parse("2026-12-14T10:30:00Z"), row.getExpiresAt().toInstant());
        assertEquals(1, created.getVersion());
        assertEquals("lang=ru", this.service.find(token).get().getData());
    }

    @Test
    void testCreatingASessionDeletesAtMostAHundredExpiredOnes() throws Exception {
        for (int i = 0; i < 150; i++) {
            this.repository.put("expired" + i, new SessionRow("", 1, ts("2026-12-14T08:00:00Z"),
                    ts("2026-12-14T08:00:00Z"), ts("2026-12-14T09:" + (10 + i % 50) + ":00Z")));
        }
        this.repository.put("alive", new SessionRow("", 1, ts("2026-12-14T09:50:00Z"), ts("2026-12-14T09:50:00Z"),
                ts("2026-12-14T10:20:00Z")));

        this.service.create(this.service.newToken(), "");
        assertEquals(2, this.repository.statements());
        assertEquals(150 + 2 - SessionService.EXPIRED_PER_CREATION, this.repository.size());

        this.service.create(this.service.newToken(), "");
        assertEquals(3, this.repository.size());
        assertTrue(this.repository.row("alive").isPresent());
    }

    @Test
    void testAnExpiredSessionIsNotFound() throws Exception {
        String token = this.service.newToken();
        this.service.create(token, "");

        this.clock.advance(Duration.ofMinutes(30).minusSeconds(1));
        assertTrue(this.service.find(token).isPresent());
        this.clock.advance(Duration.ofSeconds(1));
        assertFalse(this.service.find(token).isPresent());
    }

    @Test
    void testAValueThatIsNoTokenIsLookedUpWithoutAStatement() throws Exception {
        assertFalse(this.service.find("JSESSIONID-like-0123").isPresent());
        assertFalse(this.service.find(null).isPresent());
        this.service.delete("../../etc/passwd");

        assertEquals(0, this.repository.statements());
    }

    @Test
    void testSavingChecksTheVersionMovesTheExpiryAndMayMoveTheToken() throws Exception {
        String token = this.service.newToken();
        this.service.create(token, "lang=en");
        this.clock.advance(Duration.ofMinutes(10));

        assertTrue(this.service.save(token, 1, token, "lang=ru"));
        assertFalse(this.service.save(token, 1, token, "lang=en"), "a write on a version that is gone");
        SessionRecord saved = this.service.find(token).get();
        assertEquals("lang=ru", saved.getData());
        assertEquals(2, saved.getVersion());
        assertEquals(Instant.parse("2026-12-14T10:10:00Z"), saved.getAccessedAt());
        assertEquals(Instant.parse("2026-12-14T10:40:00Z"),
                this.repository.row(this.service.id(token)).get().getExpiresAt().toInstant());

        String newToken = this.service.newToken();
        assertTrue(this.service.save(token, 2, newToken, "account=1%2Cadmin%2Cadmin%2Cs"));
        assertFalse(this.service.find(token).isPresent());
        assertEquals(3, this.service.find(newToken).get().getVersion());
    }

    @Test
    void testTheExpiryOfAnUnchangedSessionMovesAtMostOnceAMinute() throws Exception {
        String token = this.service.newToken();
        SessionRecord created = this.service.create(token, "");
        this.repository.statements();

        this.clock.advance(Duration.ofSeconds(59));
        assertFalse(this.service.touchIfDue(token, created));
        assertEquals(0, this.repository.statements());

        this.clock.advance(Duration.ofSeconds(1));
        assertTrue(this.service.touchIfDue(token, created));
        assertEquals(1, this.repository.statements());
        assertEquals(Instant.parse("2026-12-14T10:31:00Z"),
                this.repository.row(this.service.id(token)).get().getExpiresAt().toInstant());
        assertEquals(1, this.service.find(token).get().getVersion(), "a touch is no change of the attributes");
    }

    @Test
    void testDeletingEndsTheSession() throws Exception {
        String token = this.service.newToken();
        this.service.create(token, "");

        this.service.delete(token);

        assertFalse(this.service.find(token).isPresent());
        assertEquals(0, this.repository.size());
    }

    @Test
    void testTheStoresFailureIsTheServicesException() {
        this.repository.failWith(new SessionRepositoryException("down"));
        String token = this.service.newToken();

        assertThrows(SessionServiceException.class, () -> this.service.find(token));
        assertThrows(SessionServiceException.class, () -> this.service.create(token, ""));
    }

    @Test
    void testOnlyItsOwnTokensAreWritten() {
        assertThrows(IllegalArgumentException.class, () -> this.service.create("chosen-by-an-attacker", ""));
        String token = this.service.newToken();
        assertNotEquals(token, this.service.newToken());
        assertThrows(IllegalArgumentException.class, () -> this.service.save(token, 1, "x", ""));
    }

    private static Timestamp ts(String instant) {
        return Timestamp.from(Instant.parse(instant));
    }
}
