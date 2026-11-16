package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;

class ConnectionPoolImplTest {

    private final FakeConnectionFactory factory = new FakeConnectionFactory();

    private ConnectionPoolImpl pool(int initialConnections, int maxConnections, long borrowTimeoutMillis) {
        return new ConnectionPoolImpl(this.factory, initialConnections, maxConnections, true, borrowTimeoutMillis, 1,
                0);
    }

    private static void assertCounts(ConnectionPoolImpl pool, int idle, int busy, int opening) {
        assertEquals(idle, pool.idleCount(), "idle");
        assertEquals(busy, pool.busyCount(), "busy");
        assertEquals(opening, pool.openingCount(), "opening");
    }

    /** Borrows a connection on its own thread, so a test can watch it wait */
    private static final class Borrower
            extends Thread {

        private final ConnectionPool pool;
        volatile Connection connection;
        volatile Throwable failure;
        volatile boolean interruptedAfterwards;

        Borrower(ConnectionPool pool) {
            this.pool = pool;
            setDaemon(true);
            start();
        }

        @Override
        public void run() {
            try {
                this.connection = this.pool.getConnection();
            } catch (Throwable e) {
                this.failure = e;
            }
            this.interruptedAfterwards = isInterrupted();
        }

        /** Waits until this thread is parked in the given state, e.g. waiting for the pool */
        Borrower awaitState(Thread.State state) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (getState() != state) {
                if (System.nanoTime() > deadline) {
                    throw new AssertionError("borrower is " + getState() + ", expected " + state);
                }
                Thread.sleep(5);
            }
            return this;
        }

        Borrower finish() throws InterruptedException {
            join(5000);
            assertFalse(isAlive(), "borrower still running");
            return this;
        }
    }

    @Test
    void testOpensTheInitialConnectionsAtOnce() {
        ConnectionPoolImpl pool = pool(2, 5, 100);

        assertCounts(pool, 2, 0, 0);
        assertEquals(2, this.factory.created().size());
    }

    @Test
    void testStartsEmptyWhenTheDatabaseIsDownAndConnectsOnceItIsUp() throws Exception {
        this.factory.down = true;
        ConnectionPoolImpl pool = pool(2, 5, 100);
        assertCounts(pool, 0, 0, 0);

        this.factory.down = false;
        assertNotNull(pool.getConnection());
        assertCounts(pool, 0, 1, 0);
    }

    @Test
    void testLendsTheConnectionThatWasFreed() throws Exception {
        ConnectionPoolImpl pool = pool(0, 2, 100);

        Connection first = pool.getConnection();
        pool.free(first);

        assertSame(first, pool.getConnection());
        assertEquals(1, this.factory.created().size());
    }

    @Test
    void testOpensNewConnectionsUpToTheMaximum() throws Exception {
        ConnectionPoolImpl pool = pool(0, 3, 100);

        Connection a = pool.getConnection();
        Connection b = pool.getConnection();
        Connection c = pool.getConnection();

        assertNotSame(a, b);
        assertNotSame(b, c);
        assertCounts(pool, 0, 3, 0);
    }

    @Test
    void testBorrowTimesOutWhenAllConnectionsAreInUse() throws Exception {
        ConnectionPoolImpl pool = pool(0, 2, 200);
        pool.getConnection();
        pool.getConnection();

        long start = System.nanoTime();
        ConnectionPoolException e = assertThrows(ConnectionPoolException.class, pool::getConnection);
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        assertTrue(elapsedMillis >= 190, "gave up after " + elapsedMillis + " ms");
        assertTrue(elapsedMillis < 2000, "gave up after " + elapsedMillis + " ms");
        assertTrue(e.getMessage().contains("200 ms"), e.getMessage());
        assertCounts(pool, 0, 2, 0);
    }

    @Test
    void testFailsAtOnceWhenAllConnectionsAreInUseAndWaitIfBusyIsFalse() throws Exception {
        ConnectionPoolImpl pool = new ConnectionPoolImpl(this.factory, 0, 1, false, 10_000, 1, 0);
        pool.getConnection();

        long start = System.nanoTime();
        assertThrows(ConnectionPoolException.class, pool::getConnection);

        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1000);
    }

    @Test
    void testWaitingBorrowerGetsTheConnectionThatIsFreed() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 5000);
        Connection only = pool.getConnection();

        Borrower waiting = new Borrower(pool).awaitState(Thread.State.TIMED_WAITING);
        pool.free(only);

        assertSame(only, waiting.finish().connection);
        assertNull(waiting.failure);
        assertCounts(pool, 0, 1, 0);
    }

    @Test
    void testFailedConnectIsReportedWithItsCauseAndGivesItsSlotBack() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 100);
        this.factory.down = true;

        // far more failures than slots: none of them may keep a slot
        for (int i = 0; i < 20; i++) {
            ConnectionPoolException e = assertThrows(ConnectionPoolException.class, pool::getConnection);
            assertInstanceOf(SQLException.class, e.getCause());
            assertEquals("08S01", ((SQLException) e.getCause()).getSQLState());
            assertCounts(pool, 0, 0, 0);
        }

        this.factory.down = false;
        assertNotNull(pool.getConnection());
        assertCounts(pool, 0, 1, 0);
    }

    @Test
    void testFailedConnectWakesABorrowerWaitingForTheSlot() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 5000);
        this.factory.gate = new CountDownLatch(1);
        this.factory.failNext(1);

        // the first borrower takes the only slot and hangs in connect; the second waits for the slot
        Borrower connecting = new Borrower(pool).awaitState(Thread.State.TIMED_WAITING);
        assertEquals(1, this.factory.attempts());
        Borrower waiting = new Borrower(pool).awaitState(Thread.State.TIMED_WAITING);
        assertCounts(pool, 0, 0, 1);

        long start = System.nanoTime();
        this.factory.gate.countDown();

        assertInstanceOf(ConnectionPoolException.class, connecting.finish().failure);
        assertNotNull(waiting.finish().connection, "the waiting borrower must get to try");
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 2000);
        assertCounts(pool, 0, 1, 0);
    }

    @Test
    void testInterruptedBorrowerGivesUpAndKeepsItsInterruptFlag() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 10_000);
        pool.getConnection();

        Borrower waiting = new Borrower(pool).awaitState(Thread.State.TIMED_WAITING);
        waiting.interrupt();
        waiting.finish();

        assertInstanceOf(ConnectionPoolException.class, waiting.failure);
        assertInstanceOf(InterruptedException.class, waiting.failure.getCause());
        assertTrue(waiting.interruptedAfterwards);
        assertCounts(pool, 0, 1, 0);
    }

    @Test
    void testFreeingAConnectionTwiceDoesNotCountItTwice() throws Exception {
        ConnectionPoolImpl pool = pool(0, 2, 100);
        Connection connection = pool.getConnection();

        pool.free(connection);
        pool.free(connection);
        pool.free(new FakeConnection().connection);

        assertCounts(pool, 1, 0, 0);
        Connection first = pool.getConnection();
        Connection second = pool.getConnection();
        assertSame(connection, first);
        assertNotSame(first, second);
    }

    @Test
    void testReplacesAnIdleConnectionThatNoLongerWorks() throws Exception {
        ConnectionPoolImpl pool = pool(0, 2, 100);
        Connection dropped = pool.getConnection();
        pool.free(dropped);
        this.factory.fake(dropped).valid = false;

        Connection replacement = pool.getConnection();

        assertNotSame(dropped, replacement);
        assertTrue(this.factory.fake(dropped).closed);
        assertCounts(pool, 0, 1, 0);
        assertEquals(1, this.factory.openCount());
    }

    @Test
    void testReplacesEveryDeadIdleConnectionAfterADatabaseRestart() throws Exception {
        ConnectionPoolImpl pool = pool(3, 3, 100);
        for (FakeConnection fake : this.factory.created()) {
            fake.valid = false;
        }

        Connection connection = pool.getConnection();

        assertTrue(this.factory.fake(connection).valid);
        assertCounts(pool, 0, 1, 0);
        assertEquals(4, this.factory.created().size());
        assertEquals(1, this.factory.openCount());
    }

    @Test
    void testValidationThatThrowsDoesNotKeepTheSlot() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 100);
        Connection connection = pool.getConnection();
        pool.free(connection);
        IllegalStateException driverBug = new IllegalStateException("driver bug");
        this.factory.fake(connection).validationFailure = driverBug;

        assertSame(driverBug, assertThrows(IllegalStateException.class, pool::getConnection));

        assertTrue(this.factory.fake(connection).closed);
        assertCounts(pool, 0, 0, 0);
        assertNotNull(pool.getConnection());
    }

    @Test
    void testDiscardedConnectionIsClosedAndNoLongerCounted() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 100);
        Connection broken = pool.getConnection();

        pool.discard(broken);

        assertTrue(this.factory.fake(broken).closed);
        assertCounts(pool, 0, 0, 0);
        Connection next = pool.getConnection();
        assertNotSame(broken, next);
    }

    @Test
    void testDiscardWakesABorrowerWaitingForASlot() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 5000);
        Connection broken = pool.getConnection();

        Borrower waiting = new Borrower(pool).awaitState(Thread.State.TIMED_WAITING);
        pool.discard(broken);

        assertNotNull(waiting.finish().connection);
        assertNotSame(broken, waiting.connection);
        assertCounts(pool, 0, 1, 0);
    }

    @Test
    void testDiscardingTwiceOrDiscardingAStrangerChangesNothing() throws Exception {
        ConnectionPoolImpl pool = pool(0, 2, 100);
        Connection kept = pool.getConnection();
        Connection broken = pool.getConnection();
        pool.discard(broken);

        pool.discard(broken);
        pool.discard(new FakeConnection().connection);
        pool.free(broken);

        assertCounts(pool, 0, 1, 0);
        assertFalse(this.factory.fake(kept).closed);
    }

    @Test
    void testCloseAllClosesEveryConnectionAndRefusesLaterBorrows() throws Exception {
        ConnectionPoolImpl pool = pool(2, 3, 100);
        Connection lent = pool.getConnection();
        pool.getConnection();
        pool.getConnection();
        pool.free(lent);

        pool.closeAll();

        assertEquals(0, this.factory.openCount());
        assertCounts(pool, 0, 0, 0);
        ConnectionPoolException e = assertThrows(ConnectionPoolException.class, pool::getConnection);
        assertTrue(e.getMessage().contains("closed"), e.getMessage());
    }

    @Test
    void testCloseAllMakesWaitingBorrowersGiveUp() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 10_000);
        pool.getConnection();
        Borrower waiting = new Borrower(pool).awaitState(Thread.State.TIMED_WAITING);

        long start = System.nanoTime();
        pool.closeAll();
        waiting.finish();

        assertInstanceOf(ConnectionPoolException.class, waiting.failure);
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 2000);
    }

    @Test
    void testConnectionHandedBackAfterCloseAllIsNotKept() throws Exception {
        ConnectionPoolImpl pool = pool(0, 2, 100);
        Connection freed = pool.getConnection();
        Connection discarded = pool.getConnection();

        pool.closeAll();
        pool.free(freed);
        pool.discard(discarded);

        assertCounts(pool, 0, 0, 0);
        assertEquals(0, this.factory.openCount());
    }

    @Test
    void testConnectionThatFinishesOpeningAfterCloseAllIsClosed() throws Exception {
        ConnectionPoolImpl pool = pool(0, 1, 5000);
        this.factory.gate = new CountDownLatch(1);
        Borrower connecting = new Borrower(pool).awaitState(Thread.State.TIMED_WAITING);

        pool.closeAll();
        this.factory.gate.countDown();
        connecting.finish();

        assertInstanceOf(ConnectionPoolException.class, connecting.failure);
        assertEquals(1, this.factory.created().size());
        assertEquals(0, this.factory.openCount());
        assertCounts(pool, 0, 0, 0);
    }

    @Test
    void testCloseAllTwiceIsHarmless() throws Exception {
        ConnectionPoolImpl pool = pool(1, 1, 100);

        pool.closeAll();
        pool.closeAll();

        assertEquals(0, this.factory.openCount());
    }

    @Test
    void testRetiresConnectionsOlderThanTheMaximumLifetime() throws Exception {
        ConnectionPoolImpl pool = new ConnectionPoolImpl(this.factory, 1, 2, true, 100, 1, 50);
        Connection old = this.factory.created().get(0).connection;
        Connection returnedLate = pool.getConnection();
        assertSame(old, returnedLate);

        Thread.sleep(80);
        pool.free(returnedLate);
        assertTrue(this.factory.fake(old).closed, "closed instead of going back to the idle list");
        assertCounts(pool, 0, 0, 0);

        Connection young = pool.getConnection();
        pool.free(young);
        Thread.sleep(80);
        Connection next = pool.getConnection();
        assertNotSame(young, next);
        assertTrue(this.factory.fake(young).closed, "closed instead of being lent");
        assertCounts(pool, 0, 1, 0);
    }

    @Test
    void testManyThreadsBorrowingAndHandingBackKeepTheInvariants() throws Exception {
        int maxConnections = 4;
        int threadCount = 16;
        int rounds = 400;
        ConnectionPoolImpl pool = new ConnectionPoolImpl(this.factory, 2, maxConnections, true, 5000, 1, 0);

        Set<Connection> lent = ConcurrentHashMap.newKeySet();
        AtomicInteger mostLentAtOnce = new AtomicInteger();
        AtomicInteger mostCountedAtOnce = new AtomicInteger();
        AtomicInteger failedConnects = new AtomicInteger();
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch start = new CountDownLatch(1);
        AtomicBoolean running = new AtomicBoolean(true);

        // samples idle + busy + opening, which must never exceed the maximum
        Thread sampler = new Thread(() -> {
            while (running.get()) {
                mostCountedAtOnce.accumulateAndGet(pool.totalCount(), Math::max);
            }
        });
        sampler.start();

        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < threadCount; t++) {
            Random random = new Random(t);
            Thread thread = new Thread(() -> {
                try {
                    start.await();
                    for (int round = 0; round < rounds; round++) {
                        if (random.nextInt(50) == 0) {
                            this.factory.failNext(1);
                        }
                        Connection connection;
                        try {
                            connection = pool.getConnection();
                        } catch (ConnectionPoolException e) {
                            if (e.getCause() instanceof SQLException) {
                                failedConnects.incrementAndGet();
                                continue;
                            }
                            throw e;
                        }
                        FakeConnection fake = this.factory.fake(connection);
                        if (!lent.add(connection)) {
                            throw new AssertionError(connection + " lent to two threads at once");
                        }
                        if (fake.closed || !fake.valid) {
                            throw new AssertionError(connection + " lent although closed or dead");
                        }
                        mostLentAtOnce.accumulateAndGet(lent.size(), Math::max);
                        if (random.nextBoolean()) {
                            Thread.yield();
                        }
                        lent.remove(connection);
                        int action = random.nextInt(10);
                        if (action == 0) {
                            pool.discard(connection);
                        } else {
                            if (action == 1) {
                                fake.valid = false; // the server drops it while it is idle
                            }
                            pool.free(connection);
                        }
                    }
                } catch (Throwable e) {
                    errors.add(e);
                }
            });
            thread.start();
            threads.add(thread);
        }

        start.countDown();
        for (Thread thread : threads) {
            thread.join(30_000);
            assertFalse(thread.isAlive(), "a borrower is stuck");
        }
        running.set(false);
        sampler.join();

        assertTrue(errors.isEmpty(), errors.toString());
        assertTrue(failedConnects.get() > 0, "the test should have made some connects fail");
        assertTrue(mostLentAtOnce.get() <= maxConnections, "lent at once: " + mostLentAtOnce);
        assertTrue(mostCountedAtOnce.get() <= maxConnections, "counted at once: " + mostCountedAtOnce);
        assertEquals(0, pool.busyCount());
        assertEquals(0, pool.openingCount());
        // nothing leaked: every connection still open is idle in the pool
        assertEquals(pool.idleCount(), this.factory.openCount());

        pool.closeAll();
        assertEquals(0, this.factory.openCount());
    }

}
