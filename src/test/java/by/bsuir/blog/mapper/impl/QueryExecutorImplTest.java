package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.Query;
import by.bsuir.blog.mapper.TypedQuery;
import by.bsuir.blog.mapper.exception.ConnectionPoolException;
import by.bsuir.blog.mapper.exception.QueryExecutorException;

class QueryExecutorImplTest {

    private static final String SELECT = "SELECT b_id,b_title,b_pages FROM book WHERE b_title=?";
    private static final String INSERT = "INSERT INTO book(b_title,b_pages) VALUES (?,?)";

    /** Lends one fake connection and records how it comes back */
    private static final class RecordingPool
            implements ConnectionPool {

        final FakeConnection fake = new FakeConnection();
        final List<String> handedBack = new ArrayList<>();
        ConnectionPoolException failure;

        @Override
        public Connection getConnection() throws ConnectionPoolException {
            if (this.failure != null) {
                throw this.failure;
            }
            return this.fake.connection;
        }

        @Override
        public void free(Connection connection) {
            assertSame(this.fake.connection, connection);
            this.handedBack.add("free");
        }

        @Override
        public void discard(Connection connection) {
            assertSame(this.fake.connection, connection);
            this.handedBack.add("discard");
        }

        @Override
        public void closeAll() {
        }
    }

    private final RecordingPool pool = new RecordingPool();
    private final QueryExecutorImpl executor = new QueryExecutorImpl(this.pool);

    /** Calls made on the fake statements and result sets, in order */
    private final List<String> calls = new ArrayList<>();
    private List<Map<String, Object>> rows = Collections.emptyList();
    private SQLException executeFailure;
    private SQLException closeFailure;

    QueryExecutorImplTest() {
        this.pool.fake.statements = this::statement;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(QueryExecutorImplTest.class.getClassLoader(),
                new Class<?>[] { type }, handler));
    }

    private PreparedStatement statement(String sql) {
        this.calls.add("prepare " + sql);
        return proxy(PreparedStatement.class, (proxy, method, args) -> {
            switch (method.getName()) {
            case "setObject":
                this.calls.add("setObject " + args[0] + "=" + args[1]);
                return null;
            case "executeQuery":
                this.calls.add("executeQuery");
                if (this.executeFailure != null) {
                    throw this.executeFailure;
                }
                return resultSet(this.rows);
            case "executeUpdate":
                this.calls.add("executeUpdate");
                if (this.executeFailure != null) {
                    throw this.executeFailure;
                }
                return 1;
            case "getGeneratedKeys":
                return resultSet(Collections.singletonList(row("1", 42L)));
            case "close":
                this.calls.add("statement.close");
                if (this.closeFailure != null) {
                    throw this.closeFailure;
                }
                return null;
            default:
                throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    private ResultSet resultSet(List<Map<String, Object>> rowsToReturn) {
        Iterator<Map<String, Object>> iterator = rowsToReturn.iterator();
        Map<String, Object> current = new HashMap<>();
        return proxy(ResultSet.class, (proxy, method, args) -> {
            switch (method.getName()) {
            case "next":
                current.clear();
                if (!iterator.hasNext()) {
                    return false;
                }
                current.putAll(iterator.next());
                return true;
            case "getObject": // getObject(String column, Class<T> type)
                return ((Class<?>) args[1]).cast(current.get(args[0]));
            case "getLong":
                return current.get(String.valueOf(args[0]));
            case "close":
                this.calls.add("resultSet.close");
                return null;
            default:
                throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    private static Map<String, Object> row(Object... columnsAndValues) {
        Map<String, Object> row = new HashMap<>();
        for (int i = 0; i < columnsAndValues.length; i += 2) {
            row.put((String) columnsAndValues[i], columnsAndValues[i + 1]);
        }
        return row;
    }

    private <T> TypedQuery<T> select() throws QueryExecutorException {
        return this.executor.execute(new StatementImpl(SELECT, Arrays.asList("Dune")), BookMetadata.book());
    }

    private Query insert() throws QueryExecutorException {
        return this.executor.executeUpdate(new StatementImpl(INSERT, Arrays.asList("Dune", 412)));
    }

    @Test
    void testSelectReadsEveryRowIncludingNullsAndFreesTheConnection() throws Exception {
        this.rows = Arrays.asList(row("b_id", 1L, "b_title", "Dune", "b_pages", 412),
                row("b_id", 2L, "b_title", "Dune", "b_pages", null));

        List<Book> books = this.<Book>select().getResultList();

        assertEquals(2, books.size());
        assertEquals(1L, books.get(0).getId());
        assertEquals(Integer.valueOf(412), books.get(0).getPages());
        assertEquals(2L, books.get(1).getId());
        assertNull(books.get(1).getPages());
        assertEquals(Arrays.asList("prepare " + SELECT, "setObject 1=Dune", "executeQuery", "resultSet.close",
                "statement.close"), this.calls);
        assertEquals(Arrays.asList("free"), this.pool.handedBack);
    }

    @Test
    void testStatementsRunInAutoCommitModeSoNoTransactionStaysOpen() throws Exception {
        select();
        insert();

        // no setAutoCommit(false), commit or rollback: each statement commits on its own
        assertEquals(Arrays.asList("prepareStatement1", "prepareStatement2"), this.pool.fake.calls);
    }

    @Test
    void testUpdateReturnsTheGeneratedKeyAndFreesTheConnection() throws Exception {
        Query query = insert();

        assertEquals(42L, query.generatedKey());
        assertTrue(this.calls.contains("executeUpdate"));
        assertTrue(this.calls.contains("statement.close"));
        assertEquals(Arrays.asList("free"), this.pool.handedBack);
    }

    @Test
    void testConnectionFailureDiscardsTheConnection() {
        this.executeFailure = new SQLException("Communications link failure", "08S01");

        QueryExecutorException e = assertThrows(QueryExecutorException.class, this::select);

        assertSame(this.executeFailure, e.getCause());
        assertTrue(this.calls.contains("statement.close"));
        assertEquals(Arrays.asList("discard"), this.pool.handedBack);
    }

    @Test
    void testStatementErrorFreesTheConnection() {
        this.executeFailure = new SQLIntegrityConstraintViolationException("Duplicate entry 'Dune'", "23000");

        QueryExecutorException e = assertThrows(QueryExecutorException.class, this::insert);

        assertSame(this.executeFailure, e.getCause());
        assertEquals(Arrays.asList("free"), this.pool.handedBack);
    }

    @Test
    void testErrorThatMayConcernTheConnectionDiscardsIt() {
        this.executeFailure = new SQLException("Lost connection?", "HY000");

        assertThrows(QueryExecutorException.class, this::select);

        assertEquals(Arrays.asList("discard"), this.pool.handedBack);
    }

    @Test
    void testFailedCloseDoesNotHideTheQueryFailure() {
        this.executeFailure = new SQLException("You have an error in your SQL syntax", "42000");
        this.closeFailure = new SQLException("Communications link failure", "08S01");

        QueryExecutorException e = assertThrows(QueryExecutorException.class, this::select);

        assertSame(this.executeFailure, e.getCause());
        assertArrayEquals(new Throwable[] { this.closeFailure }, this.executeFailure.getSuppressed());
        // the suppressed close failure says the connection is broken
        assertEquals(Arrays.asList("discard"), this.pool.handedBack);
    }

    @Test
    void testFailedPrepareStillHandsTheConnectionBack() {
        SQLException closed = new SQLException("No operations allowed after connection closed.", "08003");
        this.pool.fake.statements = sql -> {
            throw closed;
        };

        QueryExecutorException e = assertThrows(QueryExecutorException.class, this::insert);

        assertSame(closed, e.getCause());
        assertEquals(Arrays.asList("discard"), this.pool.handedBack);
    }

    @Test
    void testValueThatCannotBeSetNamesTheColumnAndFreesTheConnection() {
        this.rows = Collections.singletonList(row("b_id", null, "b_title", "Dune", "b_pages", 412));

        QueryExecutorException e = assertThrows(QueryExecutorException.class, this::select);

        assertTrue(e.getMessage().contains("book.b_id"), e.getMessage());
        assertInstanceOf(NullPointerException.class, e.getCause());
        assertTrue(this.calls.contains("resultSet.close"));
        assertTrue(this.calls.contains("statement.close"));
        assertEquals(Arrays.asList("free"), this.pool.handedBack);
    }

    @Test
    void testMissingConnectionIsReportedWithThePoolsReason() {
        this.pool.failure = new ConnectionPoolException("No connection came back within 5000 ms");

        QueryExecutorException e = assertThrows(QueryExecutorException.class, this::select);

        assertSame(this.pool.failure, e.getCause());
        assertTrue(this.pool.handedBack.isEmpty());
    }

    @Test
    void testTellsConnectionErrorsFromStatementErrors() {
        assertTrue(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "08S01")));
        assertTrue(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "08003")));
        assertTrue(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "HY000")));
        assertTrue(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "70100")));
        assertTrue(QueryExecutorImpl.isConnectionBroken(new SQLException("x")));

        assertFalse(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "23000")));
        assertFalse(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "22001")));
        assertFalse(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "42S02")));
        assertFalse(QueryExecutorImpl.isConnectionBroken(new SQLException("x", "40001")));
    }

}
