package by.bsuir.blog.mapper.impl;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.mapper.ConnectionFactory;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;

/**
 * A pool of at most {@code maxConnections} JDBC connections, guarded by this object's monitor.
 * <p>
 * Invariants; every field that changes is guarded by {@code this}:
 * <ul>
 * <li>each connection of the pool is either in {@code idle} or in {@code busy}, never in both;</li>
 * <li>{@code opening} counts the connections being opened right now. Their slots are reserved, so
 * {@code idle + busy + opening <= maxConnections} holds at all times;</li>
 * <li>whenever a connection becomes idle, a slot is given back or the pool is closed,
 * {@code notifyAll()} is called in the same synchronized block, and a waiting borrower re-checks its
 * condition in a loop after every wake-up. So a wake-up cannot be lost, and a spurious one does no
 * harm;</li>
 * <li>once {@code closed} is set it stays set: from then on no borrow succeeds, and every connection
 * that comes back or finishes opening is closed instead of being kept.</li>
 * </ul>
 * Opening, validating and closing a connection talk to the server and can take seconds, so they
 * happen outside the lock. Meanwhile the connection is already counted: it is in {@code busy}, or its
 * slot is reserved in {@code opening}.
 */
public class ConnectionPoolImpl
        implements ConnectionPool {

    private static final Logger LOGGER = LogManager.getLogger(ConnectionPoolImpl.class);

    private final ConnectionFactory connectionFactory;
    private final int maxConnections;
    private final boolean waitIfBusy;
    private final long borrowTimeoutMillis;
    private final int validationTimeoutSeconds;
    private final long maxLifetimeNanos;

    /** Connections ready to be lent; the most recently returned one is lent first */
    private final Deque<PooledConnection> idle = new ArrayDeque<>();
    /** Connections lent out, by identity: a driver may override equals */
    private final Map<Connection, PooledConnection> busy = new IdentityHashMap<>();
    /** Connections being opened by borrowers right now */
    private int opening;
    private boolean closed;

    /**
     * @param initialConnections connections to open at once; if the database cannot be reached,
     *        the pool starts with fewer and opens them when they are needed
     * @param waitIfBusy when all {@code maxConnections} are lent, wait for one to come back (true)
     *        or fail at once (false)
     * @param borrowTimeoutMillis how long a borrower waits for a connection to come back before it
     *        gets a {@link ConnectionPoolException}
     * @param validationTimeoutSeconds how long the check of an idle connection before it is lent may
     *        wait for the server's answer ({@link Connection#isValid}; 0 means no limit)
     * @param maxLifetimeMillis a connection older than this is closed instead of being lent again
     *        (0 means no limit); keep it below the server's {@code wait_timeout}
     */
    public ConnectionPoolImpl(ConnectionFactory connectionFactory,
            int initialConnections,
            int maxConnections,
            boolean waitIfBusy,
            long borrowTimeoutMillis,
            int validationTimeoutSeconds,
            long maxLifetimeMillis) {
        if (maxConnections < 1 || initialConnections < 0 || borrowTimeoutMillis < 0
                || validationTimeoutSeconds < 0 || maxLifetimeMillis < 0) {
            throw new IllegalArgumentException("maxConnections must be at least 1, and initialConnections,"
                    + " borrowTimeoutMillis, validationTimeoutSeconds and maxLifetimeMillis must not be negative");
        }
        this.connectionFactory = connectionFactory;
        this.maxConnections = maxConnections;
        this.waitIfBusy = waitIfBusy;
        this.borrowTimeoutMillis = borrowTimeoutMillis;
        this.validationTimeoutSeconds = validationTimeoutSeconds;
        this.maxLifetimeNanos = TimeUnit.MILLISECONDS.toNanos(maxLifetimeMillis);

        // A database that is down at startup must not stop the application from starting
        int initial = Math.min(initialConnections, maxConnections);
        for (int i = 0; i < initial; i++) {
            Connection connection;
            try {
                connection = connectionFactory.connect();
            } catch (SQLException e) {
                LOGGER.warn("Could not open the initial database connections; the pool will open them"
                        + " when they are needed", e);
                break;
            }
            synchronized (this) {
                this.idle.addLast(new PooledConnection(connection));
            }
        }
    }

    /**
     * Lends a connection: an idle one that still works if there is one, otherwise a new one if fewer
     * than {@code maxConnections} exist, otherwise the first one returned within the borrow timeout.
     * An idle connection that no longer works or has reached the maximum lifetime is closed and
     * replaced.
     *
     * @throws ConnectionPoolException if a new connection cannot be opened (the cause is the
     *         driver's exception), if none comes back in time, or if the thread is interrupted
     *         while waiting (its interrupt flag stays set)
     */
    @Override
    public Connection getConnection() throws ConnectionPoolException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(this.borrowTimeoutMillis);
        while (true) {
            PooledConnection pooled = this.takeIdleOrReserveSlot(deadline);
            if (pooled == null) {
                return this.open();
            }
            Connection connection = pooled.connection;
            if (this.isExpired(pooled)) {
                this.discard(connection);
                LOGGER.debug("Closed a database connection that reached its maximum lifetime");
                continue;
            }
            // The server may have dropped it while it was idle (restart, wait_timeout, KILL).
            // The check is a round trip, so it runs outside the lock; the connection is in busy.
            boolean valid = false;
            try {
                valid = this.isValid(connection);
            } finally {
                if (!valid) {
                    this.discard(connection);
                }
            }
            if (valid) {
                return connection;
            }
            LOGGER.info("Replaced an idle database connection that no longer worked");
        }
    }

    private boolean isExpired(PooledConnection pooled) {
        return this.maxLifetimeNanos > 0 && System.nanoTime() - pooled.openedAt >= this.maxLifetimeNanos;
    }

    private boolean isValid(Connection connection) {
        try {
            return connection.isValid(this.validationTimeoutSeconds);
        } catch (SQLException e) {
            return false;
        }
    }

    /**
     * Waits until an idle connection or a free slot is available, or the deadline passes.
     *
     * @return an idle connection, already moved to {@code busy}; or null after reserving a slot
     *         (in {@code opening}) that the caller must use to open a connection
     */
    private synchronized PooledConnection takeIdleOrReserveSlot(long deadline) throws ConnectionPoolException {
        while (true) {
            if (this.closed) {
                throw new ConnectionPoolException("The connection pool is closed");
            }
            PooledConnection pooled = this.idle.pollLast();
            if (pooled != null) {
                this.busy.put(pooled.connection, pooled);
                return pooled;
            }
            if (this.total() < this.maxConnections) {
                this.opening++;
                return null;
            }
            if (!this.waitIfBusy) {
                throw new ConnectionPoolException("All " + this.maxConnections + " connections are in use");
            }
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                throw new ConnectionPoolException("No connection came back within " + this.borrowTimeoutMillis
                        + " ms; all " + this.maxConnections + " connections are in use");
            }
            try {
                TimeUnit.NANOSECONDS.timedWait(this, remaining);
            } catch (InterruptedException e) {
                // keep the flag, so that the caller's thread still sees that it was interrupted
                Thread.currentThread().interrupt();
                throw new ConnectionPoolException("Interrupted while waiting for a connection", e);
            }
        }
    }

    /** Opens a connection in the slot that {@link #takeIdleOrReserveSlot} reserved */
    private Connection open() throws ConnectionPoolException {
        Connection connection;
        try {
            connection = this.connectionFactory.connect();
        } catch (SQLException e) {
            this.releaseSlot();
            throw new ConnectionPoolException("Cannot open a database connection", e);
        } catch (RuntimeException | Error e) {
            this.releaseSlot();
            throw e;
        }
        synchronized (this) {
            this.opening--;
            if (!this.closed) {
                this.busy.put(connection, new PooledConnection(connection));
                return connection;
            }
            this.notifyAll();
        }
        // the pool was closed while this connection was being opened
        closeQuietly(connection);
        throw new ConnectionPoolException("The connection pool is closed");
    }

    /** Gives back a reserved slot after a failed connect, so that a waiting borrower can try */
    private synchronized void releaseSlot() {
        this.opening--;
        this.notifyAll();
    }

    @Override
    public void free(Connection connection) {
        if (connection == null) {
            return;
        }
        synchronized (this) {
            PooledConnection pooled = this.busy.remove(connection);
            if (pooled == null) {
                // freed twice, or not ours: adding it would count it twice. After closeAll the
                // connection has been closed already.
                if (!this.closed) {
                    LOGGER.warn("Ignoring free() of a connection this pool has not lent");
                }
                return;
            }
            // either an idle connection or a free slot appears
            this.notifyAll();
            if (!this.closed && !this.isExpired(pooled)) {
                this.idle.addLast(pooled);
                return;
            }
        }
        closeQuietly(connection);
    }

    @Override
    public void discard(Connection connection) {
        if (connection == null) {
            return;
        }
        synchronized (this) {
            if (this.busy.remove(connection) == null) {
                if (!this.closed) {
                    LOGGER.warn("Ignoring discard() of a connection this pool has not lent");
                }
                return;
            }
            // its slot is free: a waiting borrower may open a new connection
            this.notifyAll();
        }
        closeQuietly(connection);
    }

    /**
     * Closes the pool for good, at application shutdown: waiting borrowers fail, later borrows are
     * refused, and every connection is closed, including those still lent (the application is
     * stopping, so a connection that is still lent has most likely leaked). Calling it again does
     * nothing.
     */
    @Override
    public void closeAll() {
        List<Connection> connections = new ArrayList<>();
        int lent;
        synchronized (this) {
            if (this.closed) {
                return;
            }
            this.closed = true;
            for (PooledConnection pooled : this.idle) {
                connections.add(pooled.connection);
            }
            this.idle.clear();
            lent = this.busy.size();
            connections.addAll(this.busy.keySet());
            this.busy.clear();
            this.notifyAll();
        }
        if (lent > 0) {
            LOGGER.warn("Closing the connection pool while {} connection(s) are still lent", lent);
        }
        for (Connection connection : connections) {
            closeQuietly(connection);
        }
    }

    /** Caller holds the lock */
    private int total() {
        return this.idle.size() + this.busy.size() + this.opening;
    }

    synchronized int totalCount() {
        return this.total();
    }

    synchronized int idleCount() {
        return this.idle.size();
    }

    synchronized int busyCount() {
        return this.busy.size();
    }

    synchronized int openingCount() {
        return this.opening;
    }

    @Override
    public synchronized String toString() {
        return "ConnectionPoolImpl[idle=" + this.idle.size() + ", busy=" + this.busy.size() + ", opening="
                + this.opening + ", max=" + this.maxConnections + (this.closed ? ", closed" : "") + "]";
    }

    /** A connection and when it was opened */
    private static final class PooledConnection {

        private final Connection connection;
        private final long openedAt = System.nanoTime();

        private PooledConnection(Connection connection) {
            this.connection = connection;
        }
    }

    private static void closeQuietly(Connection connection) {
        try {
            connection.close();
        } catch (SQLException | RuntimeException e) {
            LOGGER.debug("Closing a pooled connection failed", e);
        }
    }

}
