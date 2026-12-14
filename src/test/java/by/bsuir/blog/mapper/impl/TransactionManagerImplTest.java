package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.EntityManagerFactory;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.TransactionManager;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;
import by.bsuir.blog.mapper.exception.MapperException;

class TransactionManagerImplTest {

    /** Lends a new fake connection on every borrow and records how each comes back */
    private final class RecordingPool
            implements ConnectionPool {

        final List<FakeConnection> lent = Collections.synchronizedList(new ArrayList<>());
        final List<String> handedBack = Collections.synchronizedList(new ArrayList<>());
        ConnectionPoolException failure;

        @Override
        public Connection getConnection() throws ConnectionPoolException {
            if (this.failure != null) {
                throw this.failure;
            }
            FakeConnection fake = new FakeConnection();
            fake.statements = sql -> statement(fake, sql);
            this.lent.add(fake);
            return fake.connection;
        }

        @Override
        public void free(Connection connection) {
            this.handedBack.add("free " + this.indexOf(connection));
        }

        @Override
        public void discard(Connection connection) {
            this.handedBack.add("discard " + this.indexOf(connection));
        }

        private int indexOf(Connection connection) {
            synchronized (this.lent) {
                for (int i = 0; i < this.lent.size(); i++) {
                    if (this.lent.get(i).connection == connection) {
                        return i;
                    }
                }
            }
            throw new AssertionError("not lent by this pool: " + connection);
        }

        @Override
        public void closeAll() {
        }

        FakeConnection only() {
            assertEquals(1, this.lent.size(), "connections borrowed");
            return this.lent.get(0);
        }
    }

    private static final String INSERT = "INSERT INTO book(b_title,b_pages) VALUES (?,?)";
    private static final String UPDATE = "UPDATE book SET b_title=?,b_pages=? WHERE b_id=?";

    private final Table table = BookMetadata.book();
    private final RecordingPool pool = new RecordingPool();
    private final TransactionManagerImpl transactions = new TransactionManagerImpl(this.pool);
    private final EntityManager em = new EntityManagerImpl(new QueryExecutorImpl(this.pool, this.transactions));

    /** Statements run, as "connection index: SQL" */
    private final List<String> statements = Collections.synchronizedList(new ArrayList<>());
    /** If set, the next statement fails with it */
    private SQLException nextFailure;

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(TransactionManagerImplTest.class.getClassLoader(),
                new Class<?>[] { type }, handler));
    }

    private PreparedStatement statement(FakeConnection fake, String sql) {
        int index = this.pool.lent.indexOf(fake);
        return proxy(PreparedStatement.class, (proxy, method, args) -> {
            switch (method.getName()) {
            case "setObject":
            case "close":
                return null;
            case "executeUpdate":
            case "executeQuery":
                this.statements.add(index + ": " + sql);
                SQLException failure = this.nextFailure;
                if (failure != null) {
                    this.nextFailure = null;
                    throw failure;
                }
                return method.getName().equals("executeUpdate") ? (Object) 1 : emptyResultSet();
            case "getGeneratedKeys":
                return emptyResultSet();
            default:
                throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    private static ResultSet emptyResultSet() {
        return proxy(ResultSet.class, (proxy, method, args) -> {
            switch (method.getName()) {
            case "next":
                return false;
            case "close":
                return null;
            default:
                throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    private void addAndUpdate() throws MapperException {
        this.em.add(this.table, new Book(0, "Dune", 412));
        this.em.update(this.table, new Book(7, "Dune", 500));
    }

    /** The transaction calls made on a connection, without the prepareStatement calls */
    private static List<String> transactionCalls(FakeConnection fake) {
        List<String> calls = new ArrayList<>(fake.calls);
        calls.removeIf(c -> c.startsWith("prepareStatement"));
        return calls;
    }

    @Test
    void testWorkCommitsOnOneConnectionAndFreesItInAutoCommitMode() throws Exception {
        String result = this.transactions.inTransaction(() -> {
            assertTrue(this.transactions.isActive());
            this.addAndUpdate();
            return "done";
        });

        assertEquals("done", result);
        FakeConnection fake = this.pool.only();
        assertEquals(Arrays.asList("0: " + INSERT, "0: " + UPDATE), this.statements);
        assertEquals(Arrays.asList("setAutoCommit(false)", "commit", "setAutoCommit(true)"), transactionCalls(fake));
        assertTrue(fake.autoCommit);
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
        assertFalse(this.transactions.isActive());
    }

    @Test
    void testOutsideATransactionEveryStatementBorrowsAndCommitsOnItsOwn() throws Exception {
        this.addAndUpdate();

        assertEquals(Arrays.asList("0: " + INSERT, "1: " + UPDATE), this.statements);
        for (FakeConnection fake : this.pool.lent) {
            assertEquals(Collections.emptyList(), transactionCalls(fake));
        }
        assertEquals(Arrays.asList("free 0", "free 1"), this.pool.handedBack);
    }

    @Test
    void testCheckedExceptionFromTheWorkRollsBackAndPropagatesUnchanged() {
        IOException failure = new IOException("the work failed");

        IOException thrown = assertThrows(IOException.class, () -> this.transactions.inTransaction(() -> {
            this.addAndUpdate();
            throw failure;
        }));

        assertSame(failure, thrown);
        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
        assertFalse(this.transactions.isActive());
    }

    @Test
    void testRuntimeExceptionFromTheWorkRollsBack() {
        IllegalStateException failure = new IllegalStateException("bug");

        assertSame(failure, assertThrows(IllegalStateException.class, () -> this.transactions.inTransaction(() -> {
            this.addAndUpdate();
            throw failure;
        })));

        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testFailedStatementThatEndsTheWorkRollsBackAndKeepsTheConnectionIfItIsFine() {
        SQLException duplicate = new SQLException("Duplicate entry 'Dune'", "23000");
        this.nextFailure = duplicate;

        MapperException e = assertThrows(MapperException.class,
                () -> this.transactions.inTransaction(() -> this.em.add(this.table, new Book(0, "Dune", 412))));

        // MapperException <- QueryExecutorException <- the driver's exception
        assertSame(duplicate, e.getCause().getCause());
        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testFailedRollbackIsSuppressedByTheOriginalExceptionAndDiscardsTheConnection() {
        IOException failure = new IOException("the work failed");
        SQLException rollbackFailure = new SQLException("Communications link failure", "08S01");
        AtomicReference<FakeConnection> fake = new AtomicReference<>();

        IOException thrown = assertThrows(IOException.class, () -> this.transactions.inTransaction(() -> {
            this.em.add(this.table, new Book(0, "Dune", 412));
            fake.set(this.pool.only());
            fake.get().rollbackFailure = rollbackFailure;
            throw failure;
        }));

        assertSame(failure, thrown);
        assertArrayEquals(new Throwable[] { rollbackFailure }, thrown.getSuppressed());
        // auto-commit is not restored on a connection that is closed anyway
        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback"), transactionCalls(fake.get()));
        assertEquals(Arrays.asList("discard 0"), this.pool.handedBack);
        assertFalse(this.transactions.isActive());
    }

    @Test
    void testFailedCommitRollsBackAndDiscardsTheConnection() {
        AtomicReference<SQLException> commitFailure = new AtomicReference<>(
                new SQLException("Communications link failure", "08S01"));

        MapperException e = assertThrows(MapperException.class, () -> this.transactions.inTransaction(() -> {
            this.addAndUpdate();
            this.pool.only().commitFailure = commitFailure.get();
            return null;
        }));

        assertSame(commitFailure.get(), e.getCause());
        // rolled back in case the transaction is still open; auto-commit is not restored on a
        // connection that is closed anyway
        assertEquals(Arrays.asList("setAutoCommit(false)", "commit", "rollback"), transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("discard 0"), this.pool.handedBack);
    }

    @Test
    void testCommitRefusedByTheServerFreesTheConnectionAfterTheRollback() {
        SQLException deadlock = new SQLException("Deadlock found when trying to get lock", "40001");

        MapperException e = assertThrows(MapperException.class, () -> this.transactions.inTransaction(() -> {
            this.addAndUpdate();
            this.pool.only().commitFailure = deadlock;
            return null;
        }));

        assertSame(deadlock, e.getCause());
        assertEquals(Arrays.asList("setAutoCommit(false)", "commit", "rollback", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testConnectionErrorCaughtByTheWorkStillPreventsTheCommit() {
        this.nextFailure = new SQLException("Communications link failure", "08S01");

        MapperException e = assertThrows(MapperException.class, () -> this.transactions.inTransaction(() -> {
            try {
                this.em.add(this.table, new Book(0, "Dune", 412));
            } catch (MapperException ignored) {
                // the work goes on as if nothing had happened
            }
            this.em.update(this.table, new Book(7, "Dune", 500));
            return null;
        }));

        assertTrue(e.getMessage().contains("rolled back"), e.getMessage());
        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback"), transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("discard 0"), this.pool.handedBack);
    }

    @Test
    void testDeadlockCaughtByTheWorkStillPreventsTheCommit() {
        this.nextFailure = new SQLException("Deadlock found when trying to get lock", "40001");

        assertThrows(MapperException.class, () -> this.transactions.inTransaction(() -> {
            try {
                this.em.add(this.table, new Book(0, "Dune", 412));
            } catch (MapperException ignored) {
                // the server has rolled the transaction back; what follows must not commit alone
            }
            this.em.update(this.table, new Book(7, "Dune", 500));
            return null;
        }));

        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testStatementErrorCaughtByTheWorkDoesNotPreventTheCommit() throws Exception {
        this.nextFailure = new SQLException("Duplicate entry 'Dune'", "23000");

        this.transactions.inTransaction(() -> {
            try {
                this.em.add(this.table, new Book(0, "Dune", 412));
            } catch (MapperException duplicate) {
                this.em.update(this.table, new Book(7, "Dune", 500));
            }
            return null;
        });

        assertEquals(Arrays.asList("0: " + INSERT, "0: " + UPDATE), this.statements);
        assertEquals(Arrays.asList("setAutoCommit(false)", "commit", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testNestedWorkJoinsTheOuterTransaction() throws Exception {
        int result = this.transactions.inTransaction(() -> {
            this.em.add(this.table, new Book(0, "Dune", 412));
            int inner = this.transactions.inTransaction(() -> {
                this.em.update(this.table, new Book(7, "Dune", 500));
                return 2;
            });
            assertTrue(this.transactions.isActive(), "the inner call must not end the transaction");
            return inner + 1;
        });

        assertEquals(3, result);
        assertEquals(Arrays.asList("0: " + INSERT, "0: " + UPDATE), this.statements);
        assertEquals(Arrays.asList("setAutoCommit(false)", "commit", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testFailedNestedWorkRollsBackTheWholeTransactionEvenIfTheOuterWorkCatchesIt() {
        MapperException e = assertThrows(MapperException.class, () -> this.transactions.inTransaction(() -> {
            this.em.add(this.table, new Book(0, "Dune", 412));
            try {
                this.transactions.inTransaction(() -> {
                    throw new IOException("inner work failed");
                });
            } catch (IOException ignored) {
                // swallowed by the outer work
            }
            return null;
        }));

        assertTrue(e.getMessage().contains("rolled back"), e.getMessage());
        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testFailedNestedWorkThatPropagatesRollsBackOnce() {
        IOException failure = new IOException("inner work failed");

        assertSame(failure, assertThrows(IOException.class, () -> this.transactions.inTransaction(() -> {
            this.em.add(this.table, new Book(0, "Dune", 412));
            return this.transactions.inTransaction(() -> {
                throw failure;
            });
        })));

        assertEquals(Arrays.asList("setAutoCommit(false)", "rollback", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
    }

    @Test
    void testFailedStartRunsNoWorkAndDiscardsTheConnection() {
        SQLException beginFailure = new SQLException("Communications link failure", "08S01");
        this.pool.failure = null;
        List<String> ran = new ArrayList<>();
        TransactionManager failingStart = new TransactionManagerImpl(new ConnectionPool() {
            @Override
            public Connection getConnection() throws ConnectionPoolException {
                Connection connection = TransactionManagerImplTest.this.pool.getConnection();
                TransactionManagerImplTest.this.pool.only().beginFailure = beginFailure;
                return connection;
            }

            @Override
            public void free(Connection connection) {
                TransactionManagerImplTest.this.pool.free(connection);
            }

            @Override
            public void discard(Connection connection) {
                TransactionManagerImplTest.this.pool.discard(connection);
            }

            @Override
            public void closeAll() {
            }
        });

        MapperException e = assertThrows(MapperException.class, () -> failingStart.inTransaction(() -> ran.add("work")));

        assertSame(beginFailure, e.getCause());
        assertTrue(ran.isEmpty());
        assertEquals(Arrays.asList("discard 0"), this.pool.handedBack);
        assertFalse(failingStart.isActive());
    }

    @Test
    void testConnectionWhoseAutoCommitCannotBeRestoredIsDiscarded() throws Exception {
        String result = this.transactions.inTransaction(() -> {
            this.addAndUpdate();
            this.pool.only().restoreAutoCommitFailure = new SQLException("Communications link failure", "08S01");
            return "committed";
        });

        assertEquals("committed", result);
        assertEquals(Arrays.asList("setAutoCommit(false)", "commit", "setAutoCommit(true)"),
                transactionCalls(this.pool.only()));
        assertEquals(Arrays.asList("discard 0"), this.pool.handedBack);
    }

    @Test
    void testNoConnectionIsAMapperExceptionAndBindsNothing() {
        this.pool.failure = new ConnectionPoolException("No connection came back within 5000 ms");

        MapperException e = assertThrows(MapperException.class, () -> this.transactions.inTransaction(() -> "never"));

        assertSame(this.pool.failure, e.getCause());
        assertFalse(this.transactions.isActive());
        assertTrue(this.pool.handedBack.isEmpty());
    }

    @Test
    void testNullWorkIsAMapperException() {
        assertThrows(MapperException.class, () -> this.transactions.inTransaction(null));
        assertTrue(this.pool.lent.isEmpty());
    }

    @Test
    void testBindingIsClearedAfterAFailureSoTheNextStatementRunsOnItsOwn() throws Exception {
        assertThrows(IOException.class, () -> this.transactions.inTransaction(() -> {
            this.em.add(this.table, new Book(0, "Dune", 412));
            throw new IOException("the work failed");
        }));

        this.em.update(this.table, new Book(7, "Dune", 500));

        assertFalse(this.transactions.isActive());
        assertEquals(Arrays.asList("0: " + INSERT, "1: " + UPDATE), this.statements);
        assertEquals(Collections.emptyList(), transactionCalls(this.pool.lent.get(1)));
        assertEquals(Arrays.asList("free 0", "free 1"), this.pool.handedBack);
    }

    @Test
    void testOtherThreadsRunOutsideTheTransaction() throws Exception {
        AtomicReference<Boolean> activeInOtherThread = new AtomicReference<>();
        AtomicReference<Throwable> otherThreadFailure = new AtomicReference<>();

        this.transactions.inTransaction(() -> {
            this.em.add(this.table, new Book(0, "Dune", 412));
            Thread other = new Thread(() -> {
                try {
                    activeInOtherThread.set(this.transactions.isActive());
                    this.em.update(this.table, new Book(7, "Dune", 500));
                } catch (Throwable t) {
                    otherThreadFailure.set(t);
                }
            });
            other.start();
            other.join();
            return null;
        });

        assertEquals(null, otherThreadFailure.get());
        assertEquals(Boolean.FALSE, activeInOtherThread.get());
        assertEquals(Arrays.asList("0: " + INSERT, "1: " + UPDATE), this.statements);
        assertEquals(Collections.emptyList(), transactionCalls(this.pool.lent.get(1)));
        assertEquals(Arrays.asList("free 1", "free 0"), this.pool.handedBack);
    }

    @Test
    void testFactoryGivesAnEntityManagerThatJoinsItsTransactions() throws Exception {
        EntityManagerFactory factory = new EntityManagerFactoryImpl(this.pool);
        EntityManager factoryEm = factory.entityManager();

        factory.transactionManager().inTransaction(() -> {
            factoryEm.add(this.table, new Book(0, "Dune", 412));
            factoryEm.update(this.table, new Book(7, "Dune", 500));
            return null;
        });

        assertEquals(Arrays.asList("0: " + INSERT, "0: " + UPDATE), this.statements);
        assertEquals(Arrays.asList("free 0"), this.pool.handedBack);
        assertNotSame(factory.transactionManager(), new EntityManagerFactoryImpl(this.pool).transactionManager());
    }

}
