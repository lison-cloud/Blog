package by.bsuir.blog.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.dto.SessionRecord;
import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.repository.SessionRepository;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.SessionService;
import by.bsuir.blog.service.exception.SessionServiceException;

public class SessionServiceImpl
        implements SessionService {

    private static final Logger LOGGER = LogManager.getLogger(SessionServiceImpl.class);

    private static final int TOKEN_BYTES = 32;

    /** 32 bytes in base64url without padding */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private final SessionRepository sessionRepository;
    /** "Now" for the dates ({@code Clock.systemUTC()} in the application, a fixed clock in tests) */
    private final Clock clock;
    private final SecureRandom random;
    private final Duration idleTimeout;

    public SessionServiceImpl(SessionRepository sessionRepository, Clock clock, SecureRandom random,
            Duration idleTimeout) {
        this.sessionRepository = sessionRepository;
        this.clock = clock;
        this.random = random;
        this.idleTimeout = idleTimeout;
    }

    /** Now in whole seconds, as a DATETIME holds it (MySQL would round a fraction) */
    private Instant now() {
        return this.clock.instant().truncatedTo(ChronoUnit.SECONDS);
    }

    @Override
    public Duration idleTimeout() {
        return this.idleTimeout;
    }

    @Override
    public String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        this.random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Override
    public boolean isToken(String value) {
        return value != null && TOKEN.matcher(value).matches();
    }

    @Override
    public String id(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            char[] hex = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                hex[2 * i] = HEX[(digest[i] >> 4) & 0xf];
                hex[2 * i + 1] = HEX[digest[i] & 0xf];
            }
            return new String(hex);
        } catch (NoSuchAlgorithmException e) {
            // every Java platform must provide SHA-256
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Optional<SessionRecord> find(String token) throws SessionServiceException {
        if (!isToken(token)) {
            return Optional.empty();
        }
        try {
            return this.sessionRepository.find(id(token), Timestamp.from(now())).map(SessionServiceImpl::record);
        } catch (RepositoryException e) {
            throw new SessionServiceException(e);
        }
    }

    @Override
    public SessionRecord create(String token, String data) throws SessionServiceException {
        checkToken(token);
        Instant now = now();
        try {
            this.sessionRepository.insert(id(token), new SessionRow(data, 1, Timestamp.from(now),
                    Timestamp.from(now), Timestamp.from(now.plus(this.idleTimeout))));
            int deleted = this.sessionRepository.deleteExpired(Timestamp.from(now), EXPIRED_PER_CREATION);
            if (deleted > 0) {
                LOGGER.debug("Deleted {} expired sessions", deleted);
            }
        } catch (RepositoryException e) {
            throw new SessionServiceException(e);
        }
        return new SessionRecord(data, 1, now, now);
    }

    @Override
    public boolean save(String token, long version, String newToken, String data) throws SessionServiceException {
        checkToken(token);
        checkToken(newToken);
        Instant now = now();
        try {
            return this.sessionRepository.update(id(token), version, id(newToken), data, Timestamp.from(now),
                    Timestamp.from(now.plus(this.idleTimeout)));
        } catch (RepositoryException e) {
            throw new SessionServiceException(e);
        }
    }

    @Override
    public boolean touchIfDue(String token, SessionRecord session) throws SessionServiceException {
        checkToken(token);
        Instant now = now();
        if (session.getAccessedAt().plus(TOUCH_INTERVAL).isAfter(now)) {
            return false;
        }
        try {
            this.sessionRepository.touch(id(token), Timestamp.from(now), Timestamp.from(now.plus(this.idleTimeout)));
            return true;
        } catch (RepositoryException e) {
            throw new SessionServiceException(e);
        }
    }

    @Override
    public void delete(String token) throws SessionServiceException {
        if (!isToken(token)) {
            return;
        }
        try {
            this.sessionRepository.delete(id(token));
        } catch (RepositoryException e) {
            throw new SessionServiceException(e);
        }
    }

    /** The tokens this service writes are its own; anything else is a mistake of the caller */
    private void checkToken(String token) {
        if (!isToken(token)) {
            throw new IllegalArgumentException("not a session token");
        }
    }

    private static SessionRecord record(SessionRow row) {
        return new SessionRecord(row.getData(), row.getVersion(), row.getCreatedAt().toInstant(),
                row.getAccessedAt().toInstant());
    }
}
