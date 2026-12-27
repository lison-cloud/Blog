package by.bsuir.blog.health;

import java.sql.Connection;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;

/**
 * Whether the application can serve its pages: whether the connection pool can lend a connection.
 * The readiness check ({@code /health/ready}) asks it on every probe.
 * <p>
 * A check borrows one connection and hands it back at once, so it costs what the first statement
 * of a page costs: an idle connection is checked by the pool ({@code isValid}, at most
 * {@code validationTimeoutSeconds}), and if there is none a new one is opened (at most the URL's
 * {@code connectTimeout}, then the TLS handshake and sign-in, bounded by {@code socketTimeout}).
 * When every connection is lent, it waits for one like a page does ({@code borrowTimeoutMillis}),
 * so a pool exhausted by slow requests also counts as not ready.
 * <p>
 * A probe runs every few seconds, so a failure is logged at WARN once, when the answer changes from
 * ready (or unknown) to not ready, with the causes' messages and no stack trace; the following
 * failures are logged at DEBUG, and the return to ready at INFO.
 */
public final class DatabaseReadiness {

    private static final Logger LOGGER = LogManager.getLogger(DatabaseReadiness.class);

    private final ConnectionPool pool;
    /** The last answer: null before the first check */
    private final AtomicReference<Boolean> lastAnswer = new AtomicReference<>();

    public DatabaseReadiness(ConnectionPool pool) {
        this.pool = pool;
    }

    /** True if the pool lent a connection (which went straight back), false otherwise */
    public boolean isReady() {
        Connection connection;
        try {
            connection = this.pool.getConnection();
        } catch (ConnectionPoolException | RuntimeException e) {
            if (Boolean.FALSE.equals(this.lastAnswer.getAndSet(Boolean.FALSE))) {
                LOGGER.debug("Still not ready: {}", describe(e));
            } else {
                LOGGER.warn("Not ready: the database cannot be reached: {}", describe(e));
            }
            return false;
        }
        this.pool.free(connection);
        if (Boolean.FALSE.equals(this.lastAnswer.getAndSet(Boolean.TRUE))) {
            LOGGER.info("Ready again: the database answers");
        }
        return true;
    }

    /** The messages of the exception and its causes, without a stack trace */
    static String describe(Throwable e) {
        StringBuilder text = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (text.length() > 0) {
                text.append(" <- ");
            }
            text.append(t.getClass().getSimpleName());
            if (t.getMessage() != null) {
                text.append(": ").append(t.getMessage().replaceAll("\\s+", " ").trim());
            }
        }
        return text.toString();
    }
}
