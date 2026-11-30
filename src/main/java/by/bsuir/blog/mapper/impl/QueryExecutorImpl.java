package by.bsuir.blog.mapper.impl;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Query;
import by.bsuir.blog.mapper.QueryExecutor;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.TypedQuery;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;
import by.bsuir.blog.mapper.exception.QueryExecutorException;

/**
 * Runs one statement on a connection borrowed from the pool, and always hands the connection back.
 * <p>
 * Each statement runs in auto-commit mode, the mode the pool lends connections in, so it is its own
 * transaction: nothing stays open on an idle pooled connection, not even the metadata locks that a
 * SELECT takes.
 * <p>
 * After an {@link SQLException} the connection goes back with {@link ConnectionPool#free} only if
 * the error is clearly about the statement: its SQLState class is one of
 * {@link #STATEMENT_ERROR_CLASSES} (a duplicate key, a value too long, a syntax error, a deadlock
 * victim). After any other SQLException, including connection failures (class 08) and errors
 * without an SQLState, the connection is handed back with {@link ConnectionPool#discard} and closed.
 * That costs a reconnect when the connection was fine, which is cheap; and a dead connection that is
 * freed anyway is caught by the pool's check before it is lent again.
 * <p>
 * Inside a transaction of its {@link TransactionManagerImpl} (one bound to the current thread), the
 * executor instead runs the statement on the transaction's connection, does not commit, and does not
 * hand the connection back: the transaction manager does that when the transaction ends. A failed
 * statement is reported to the transaction
 * ({@link TransactionManagerImpl.Transaction#statementFailed}), which applies the same rule to decide
 * whether the connection is suspect.
 */
public class QueryExecutorImpl
        implements QueryExecutor {

    private static final Logger LOGGER = LogManager.getLogger(QueryExecutorImpl.class);

    /**
     * SQLState classes of errors that concern the statement, not the connection: 21 cardinality
     * violation, 22 data exception, 23 integrity constraint violation, 40 transaction rollback,
     * 42 syntax error or access rule violation, 44 with check option violation
     */
    private static final List<String> STATEMENT_ERROR_CLASSES = Arrays.asList("21", "22", "23", "40", "42", "44");

    private static QueryExecutor instance;

    private final ConnectionPool pool;
    /** Whose transactions this executor joins; null for none */
    private final TransactionManagerImpl transactions;

    /** An executor that never runs in a transaction; package-private for tests */
    QueryExecutorImpl(ConnectionPool pool) {
        this(pool, null);
    }

    /**
     * @param transactions the manager whose transaction, when one is bound to the current thread, the
     *        statements run in; null for none
     */
    public QueryExecutorImpl(ConnectionPool pool, TransactionManagerImpl transactions) {
        this.pool = pool;
        this.transactions = transactions;
    }

    /** A shared executor that never runs in a transaction */
    public static QueryExecutor newInstance(ConnectionPool pool) {
        if (instance == null) {
            synchronized (QueryExecutorImpl.class) {
                if (instance == null) {
                    instance = new QueryExecutorImpl(pool);
                }
            }
        }
        return instance;
    }

    @Override
    public <T> TypedQuery<T> execute(Statement st, Table table) throws QueryExecutorException {
        Lease lease = this.lease();
        try (PreparedStatement ps = lease.connection.prepareStatement(st.statement())) {
            this.prepareStatement(ps, st.statementValue());
            try (ResultSet set = ps.executeQuery()) {
                return new TypedQueryImpl<>(this.<T>initObject(set, table));
            }
        } catch (SQLException e) {
            lease.failed(e);
            throw new QueryExecutorException("Query failed: " + st.statement(), e);
        } finally {
            lease.end();
        }
    }

    @Override
    public Query executeUpdate(Statement st) throws QueryExecutorException {
        Lease lease = this.lease();
        try (PreparedStatement ps = lease.connection.prepareStatement(st.statement(),
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            this.prepareStatement(ps, st.statementValue());
            ps.executeUpdate();

            QueryImpl query = new QueryImpl();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    long key = keys.getLong(1);
                    query.generatedKeys = key > 0 ? key : -1;
                }
            }
            return query;
        } catch (SQLException e) {
            lease.failed(e);
            throw new QueryExecutorException("Statement failed: " + st.statement(), e);
        } finally {
            lease.end();
        }
    }

    /** The connection for one statement: the current transaction's, or a newly borrowed one */
    private Lease lease() throws QueryExecutorException {
        TransactionManagerImpl.Transaction tx = this.transactions == null ? null : this.transactions.current();
        if (tx != null) {
            return new Lease(tx.connection, tx);
        }
        try {
            return new Lease(this.pool.getConnection(), null);
        } catch (ConnectionPoolException e) {
            throw new QueryExecutorException("No database connection available", e);
        }
    }

    /** A connection used for one statement, and how it is handed back */
    private final class Lease {

        private final Connection connection;
        /** The transaction the connection belongs to; null if it was borrowed for this statement */
        private final TransactionManagerImpl.Transaction transaction;
        private boolean broken;

        private Lease(Connection connection, TransactionManagerImpl.Transaction transaction) {
            this.connection = connection;
            this.transaction = transaction;
        }

        private void failed(SQLException e) {
            if (this.transaction != null) {
                this.transaction.statementFailed(e);
            } else {
                this.broken = isBrokenAfter(e);
            }
        }

        /** Hands a borrowed connection back; a transaction's connection stays with the transaction */
        private void end() {
            if (this.transaction != null) {
                return;
            }
            if (this.broken) {
                QueryExecutorImpl.this.pool.discard(this.connection);
            } else {
                QueryExecutorImpl.this.pool.free(this.connection);
            }
        }
    }

    private static boolean isBrokenAfter(SQLException e) {
        boolean broken = isConnectionBroken(e);
        if (broken) {
            LOGGER.info("Closing a database connection after an error with SQLState {}", e.getSQLState());
        }
        return broken;
    }

    /**
     * Whether the connection must be closed after this exception: true unless the exception, and
     * every exception suppressed by it (such as a failed close), is about the statement.
     */
    static boolean isConnectionBroken(SQLException e) {
        if (!isStatementError(e)) {
            return true;
        }
        for (Throwable suppressed : e.getSuppressed()) {
            if (suppressed instanceof SQLException && !isStatementError((SQLException) suppressed)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStatementError(SQLException e) {
        String state = e.getSQLState();
        return state != null && state.length() >= 2 && STATEMENT_ERROR_CLASSES.contains(state.substring(0, 2));
    }

    /**
     * Reads every row into a new object. An {@link SQLException} from the result set propagates as
     * is; a value that cannot be set (for example a NULL for a primitive field) becomes a
     * {@link QueryExecutorException} naming the column.
     */
    @SuppressWarnings("unchecked")
    private <T> LinkedList<T> initObject(ResultSet set, Table table) throws SQLException, QueryExecutorException {
        LinkedList<T> list = new LinkedList<>();
        while (set.next()) {
            T object = (T) table.constructor().newInstance();
            for (String column : table.columns()) {
                Field<Object, Object> field = table.get(column);
                Object value = set.getObject(column, field.fClass());
                try {
                    field.set(object, value);
                } catch (RuntimeException e) {
                    // the value itself is left out: it could be a password hash
                    throw new QueryExecutorException("Cannot set " + table.name() + "." + column + " from a "
                            + (value == null ? "NULL" : value.getClass().getSimpleName()), e);
                }
            }
            list.add(object);
        }
        return list;
    }

    private void prepareStatement(PreparedStatement ps, List<Object> values) throws SQLException {
        for (int i = 1; i <= values.size(); i++) {
            ps.setObject(i, values.get(i - 1));
        }
    }

    private static class QueryImpl
            implements Query {

        private long generatedKeys;

        @Override
        public long generatedKey() {
            return this.generatedKeys;
        }

    }

    private static class TypedQueryImpl<T>
            extends QueryImpl
            implements TypedQuery<T> {

        private LinkedList<T> resultList;

        private TypedQueryImpl(LinkedList<T> list) {
            this.resultList = list;
        }

        @Override
        public T getSingleResult() {
            return !resultList.isEmpty() ? resultList.getFirst() : null;
        }

        @Override
        public List<T> getResultList() {
            return resultList;
        }

    }

}
