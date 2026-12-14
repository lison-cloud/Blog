package by.bsuir.blog.mapper.impl;

import java.util.LinkedList;
import java.util.List;
import java.util.SortedMap;

import by.bsuir.blog.mapper.BaseQuery;
import by.bsuir.blog.mapper.Entry;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Root;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.InvalidQueryException;

/**
 * Base of the criteria queries.
 * <p>
 * The builder methods ({@code values}, {@code set}, {@code where}, ...) return the query so calls can
 * be chained, and the interfaces declare no checked exceptions for them. So they do not throw when
 * given something they cannot use: they record the first such problem with {@link #reject}, and
 * {@code EntityManagerImpl} calls {@link #validate()} before it runs the query, which turns the
 * problem into a checked {@link InvalidQueryException}. {@link #statement()} of a rejected query
 * throws {@link IllegalStateException}.
 */
public abstract class AbstractCommonQuery
        implements BaseQuery {

    private String problem;
    private Throwable problemCause;

    /** Records a problem with the query; only the first one is kept */
    protected final void reject(String message, Throwable cause) {
        if (this.problem == null) {
            this.problem = message;
            this.problemCause = cause;
        }
    }

    protected final void reject(String message) {
        this.reject(message, null);
    }

    /**
     * What the query still lacks before it can run (for example an INSERT whose values were never
     * given), or null if it is complete
     */
    protected String missingPart() {
        return null;
    }

    /**
     * Throws an {@link InvalidQueryException} if a builder method recorded a problem or the query is
     * incomplete
     */
    final void validate() throws InvalidQueryException {
        if (this.problem != null) {
            throw new InvalidQueryException(this.problem, this.problemCause);
        }
        String missing = this.missingPart();
        if (missing != null) {
            throw new InvalidQueryException(missing);
        }
    }

    /** {@link #parse} for a query that passes {@link #validate()}; throws IllegalStateException otherwise */
    protected final Statement parseValid(Root root) {
        try {
            this.validate();
        } catch (InvalidQueryException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        return parse(root);
    }

    /**
     * Reads the value of {@code column} from {@code obj} for an INSERT or UPDATE, or rejects the query
     * if the value is missing although the column is not nullable, or cannot be read at all (for
     * example because {@code obj} is not of the table's class).
     *
     * @return the value; meaningless if the query was rejected
     */
    protected final Object valueOf(Table table, String column, Object obj) {
        Field<Object, Object> field = table.get(column);
        if (field == null) {
            this.reject("Table " + table.name() + " has no column " + column);
            return null;
        }
        Object value;
        try {
            value = field.get(obj);
        } catch (RuntimeException e) {
            this.reject("Cannot read " + table.name() + "." + column + " from a " + obj.getClass().getName(), e);
            return null;
        }
        if (value == null && !field.isNull()) {
            this.reject("Column " + table.name() + "." + column + " is not nullable, but its value is null");
        }
        return value;
    }

    public static Statement parse(Root root) {

        StringBuilder b = new StringBuilder();
        List<Object> val = new LinkedList<>();

        SortedMap<String, Entry> sm = root.queryPartMap();

        for (String p : sm.keySet()) {
            Entry e = sm.get(p);

            if (e == null) {
                continue;
            }
            b.append(p);
            if (e.exp() == null)
                continue;
            b.append(e.exp());
            if (e.objects() != null)
                val.addAll(e.objects());

        }

        return new StatementImpl(b.toString(), val);
    }

    protected static class SQLStatement {

        protected static final String SELECT = "SELECT ";
        protected static final String FROM = " FROM ";
        protected static final String WHERE = " WHERE ";
        protected static final String DELETE_FROM = "DELETE FROM ";
        protected static final String UPDATE = "UPDATE ";
        protected static final String SET = " SET ";
        protected static final String INSERT_INTO = "INSERT INTO ";
        protected static final String VALUES = " VALUES ";
        protected static final String ORDER_BY = " ORDER BY ";
        protected static final String DESC = " DESC ";
    }

}
