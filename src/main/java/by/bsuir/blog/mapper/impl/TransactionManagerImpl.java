package by.bsuir.blog.mapper.impl;

import java.sql.Connection;
import java.sql.SQLException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.TransactionManager;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;
import by.bsuir.blog.mapper.exception.MapperException;

/**
 * Binds one pooled connection to the current thread for the duration of
 * {@link #inTransaction}; see {@link TransactionManager} for the contract.
 * <p>
 * {@link QueryExecutorImpl}s built with this manager ask {@link #current()} for the bound transaction
 * and run their statements on its connection, telling it about failures through
 * {@link Transaction#statementFailed}.
 * <p>
 * The connection goes back to the pool with {@link ConnectionPool#free} only if the transaction ended
 * cleanly (committed, or rolled back without error) and auto-commit was restored; in every other case
 * (a failed start, commit or rollback, a statement error that may concern the connection, anything
 * unexpected) it goes back with {@link ConnectionPool#discard}, so a connection in an unknown state is
 * never lent again.
 * <p>
 * Callback rather than begin/commit objects: the manager, not the caller, decides when the
 * transaction ends, so a service cannot forget the commit, the rollback, or the removal of the thread
 * binding on some path.
 */
public class TransactionManagerImpl
        implements TransactionManager {

    private static final Logger LOGGER = LogManager.getLogger(TransactionManagerImpl.class);

    private final ConnectionPool pool;

    /** The transaction of the current thread; set only during the outermost inTransaction call */
    private final ThreadLocal<Transaction> current = new ThreadLocal<>();

    public TransactionManagerImpl(ConnectionPool pool) {
        this.pool = pool;
    }

    @Override
    public <T, E extends Exception> T inTransaction(Work<T, E> work) throws E, MapperException {
        if (work == null) {
            throw new MapperException("The work to run in a transaction is null");
        }
        Transaction outer = this.current.get();
        if (outer != null) {
            return joined(outer, work);
        }

        Transaction tx = new Transaction(this.borrow());
        this.current.set(tx);
        try {
            return this.run(tx, work);
        } finally {
            this.current.remove();
            this.end(tx);
        }
    }

    @Override
    public boolean isActive() {
        return this.current.get() != null;
    }

    /** The transaction bound to the current thread, or null */
    Transaction current() {
        return this.current.get();
    }

    /** Runs nested work in the outer transaction; if it fails, the outer one must roll back */
    private static <T, E extends Exception> T joined(Transaction tx, Work<T, E> work) throws E {
        try {
            return work.execute();
        } catch (Throwable t) {
            tx.rollbackOnly = true;
            throw t;
        }
    }

    private <T, E extends Exception> T run(Transaction tx, Work<T, E> work) throws E, MapperException {
        try {
            tx.connection.setAutoCommit(false);
        } catch (SQLException e) {
            throw new MapperException("Cannot start a transaction", e);
        }

        T result;
        try {
            result = work.execute();
        } catch (Throwable t) {
            this.rollback(tx, t);
            throw t;
        }

        if (tx.rollbackOnly) {
            MapperException e = new MapperException("Transaction rolled back: a nested unit of work or a statement"
                    + " in it failed in a way that does not allow a commit");
            this.rollback(tx, e);
            throw e;
        }

        try {
            tx.connection.commit();
        } catch (SQLException e) {
            if (QueryExecutorImpl.isConnectionBroken(e)) {
                tx.broken = true;
            }
            MapperException failure = new MapperException("Commit failed", e);
            // the transaction may still be open on the server
            this.rollback(tx, failure);
            throw failure;
        }
        tx.ended = true;
        return result;
    }

    /** Rolls back; a failure is added to {@code cause}, the exception being reported, and not thrown */
    private void rollback(Transaction tx, Throwable cause) {
        try {
            tx.connection.rollback();
            tx.ended = true;
        } catch (SQLException | RuntimeException e) {
            LOGGER.warn("Rollback failed; the connection will be closed", e);
            cause.addSuppressed(e);
        }
    }

    /** Restores auto-commit and hands the connection back; never throws */
    private void end(Transaction tx) {
        boolean reusable = tx.ended && !tx.broken;
        if (reusable) {
            try {
                tx.connection.setAutoCommit(true);
            } catch (SQLException | RuntimeException e) {
                LOGGER.info("Cannot restore auto-commit; the connection will be closed", e);
                reusable = false;
            }
        }
        if (reusable) {
            this.pool.free(tx.connection);
        } else {
            this.pool.discard(tx.connection);
        }
    }

    private Connection borrow() throws MapperException {
        try {
            return this.pool.getConnection();
        } catch (ConnectionPoolException e) {
            throw new MapperException("No database connection available", e);
        }
    }

    /** A connection bound to a thread, and what has happened to it */
    static final class Transaction {

        final Connection connection;
        /** A failure means the transaction must not commit */
        boolean rollbackOnly;
        /** A failure means the connection may be unusable */
        boolean broken;
        /** Committed or rolled back without error */
        boolean ended;

        private Transaction(Connection connection) {
            this.connection = connection;
        }

        /**
         * Called by the executor when a statement on this connection failed. The transaction must
         * roll back if the connection may be broken, or if the server has already rolled it back
         * (SQLState class 40: deadlock, serialization failure); after any other statement error MySQL
         * has undone only that statement, and the work may go on.
         */
        void statementFailed(SQLException e) {
            if (QueryExecutorImpl.isConnectionBroken(e)) {
                this.broken = true;
                this.rollbackOnly = true;
            } else if (e.getSQLState() != null && e.getSQLState().startsWith("40")) {
                this.rollbackOnly = true;
            }
        }
    }

}
