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

    /** Package-private for tests; the application uses {@link #newInstance} */
    QueryExecutorImpl(ConnectionPool pool) {
        this.pool = pool;
    }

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
        Connection con = this.borrow();
        boolean broken = false;
        try (PreparedStatement ps = con.prepareStatement(st.statement())) {
            this.prepareStatement(ps, st.statementValue());
            try (ResultSet set = ps.executeQuery()) {
                return new TypedQueryImpl<>(this.<T>initObject(set, table));
            }
        } catch (SQLException e) {
            broken = isBrokenAfter(e);
            throw new QueryExecutorException("Query failed: " + st.statement(), e);
        } finally {
            this.handBack(con, broken);
        }
    }

    @Override
    public Query executeUpdate(Statement st) throws QueryExecutorException {
        Connection con = this.borrow();
        boolean broken = false;
        try (PreparedStatement ps = con.prepareStatement(st.statement(), java.sql.Statement.RETURN_GENERATED_KEYS)) {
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
            broken = isBrokenAfter(e);
            throw new QueryExecutorException("Statement failed: " + st.statement(), e);
        } finally {
            this.handBack(con, broken);
        }
    }

    private Connection borrow() throws QueryExecutorException {
        try {
            return this.pool.getConnection();
        } catch (ConnectionPoolException e) {
            throw new QueryExecutorException("No database connection available", e);
        }
    }

    private void handBack(Connection con, boolean broken) {
        if (broken) {
            this.pool.discard(con);
        } else {
            this.pool.free(con);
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
