package by.bsuir.blog.mapper.impl;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import by.bsuir.blog.mapper.ConnectionFactory;

/**
 * A {@link ConnectionFactory} for the pool tests: it hands out {@link FakeConnection}s, and can
 * play a database that is down, fails a given number of connects, or is slow to answer.
 */
final class FakeConnectionFactory
        implements ConnectionFactory {

    private final List<FakeConnection> created = new ArrayList<>();
    private final AtomicInteger attempts = new AtomicInteger();
    private final AtomicInteger failuresToCome = new AtomicInteger();

    /** While true, every connect fails as if the server were unreachable */
    volatile boolean down;
    /** If set, every connect waits for it first, as if the server were slow to answer */
    volatile CountDownLatch gate;

    @Override
    public Connection connect() throws SQLException {
        this.attempts.incrementAndGet();
        CountDownLatch g = this.gate;
        if (g != null) {
            try {
                if (!g.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("the test never opened the gate");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new SQLException("interrupted", "08001", e);
            }
        }
        if (this.down || this.failuresToCome.getAndUpdate(n -> n > 0 ? n - 1 : 0) > 0) {
            throw new SQLException("Communications link failure (fake)", "08S01");
        }
        FakeConnection fake = new FakeConnection();
        synchronized (this) {
            this.created.add(fake);
        }
        return fake.connection;
    }

    /** Makes the next {@code count} connects fail */
    void failNext(int count) {
        this.failuresToCome.set(count);
    }

    int attempts() {
        return this.attempts.get();
    }

    synchronized List<FakeConnection> created() {
        return new ArrayList<>(this.created);
    }

    /** Connections this factory made that nobody has closed */
    synchronized long openCount() {
        return this.created.stream().filter(c -> !c.closed).count();
    }

    synchronized FakeConnection fake(Connection connection) {
        for (FakeConnection c : this.created) {
            if (c.connection == connection) {
                return c;
            }
        }
        throw new IllegalArgumentException("not made by this factory: " + connection);
    }

}
