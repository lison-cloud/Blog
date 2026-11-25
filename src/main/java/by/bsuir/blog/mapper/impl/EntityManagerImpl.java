package by.bsuir.blog.mapper.impl;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import by.bsuir.blog.mapper.BaseQuery;
import by.bsuir.blog.mapper.ConnectionPool;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaDelete;
import by.bsuir.blog.mapper.CriteriaInsert;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.CriteriaUpdate;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Predicate;
import by.bsuir.blog.mapper.Query;
import by.bsuir.blog.mapper.QueryExecutor;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.TypedQuery;
import by.bsuir.blog.mapper.exception.InvalidQueryException;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.exception.QueryExecutorException;

/**
 * Runs queries through a {@link QueryExecutor}.
 * <p>
 * Every method that declares {@link MapperException} reports bad arguments (a null table, object,
 * query or SQL text, a null value for a column that is not nullable, an object of the wrong class)
 * as an {@link InvalidQueryException} before anything is sent to the database, and a failed
 * statement as a {@link MapperException} whose cause is the executor's exception. A typo in a column
 * name passed to {@link Table#getColumn} is still the unchecked {@code NoSuchColumnException}, thrown
 * where the caller builds the query: it is a bug in the calling code, not a runtime condition.
 */
public class EntityManagerImpl
        implements EntityManager {

    private final CriteriaBuilder criteriaBuilder;
    private final QueryExecutor queryExecutor;

    public EntityManagerImpl(ConnectionPool pool) {
        this(QueryExecutorImpl.newInstance(pool));
    }

    /** For tests, and for a factory that builds its own executor */
    EntityManagerImpl(QueryExecutor queryExecutor) {
        this.queryExecutor = queryExecutor;
        this.criteriaBuilder = CriteriaBuilderImpl.newInstance();
    }

    @Override
    public CriteriaBuilder criteriaBuilder() {
        return criteriaBuilder;
    }

    @Override
    public long add(Table table, Object obj) throws MapperException {
        requireTable(table);
        CriteriaInsert ci = this.criteriaBuilder.createInsert(table);
        return this.createQuery(ci.values(obj)).generatedKey();
    }

    @Override
    public void update(Table table, Object obj) throws MapperException {
        requireTable(table);
        CriteriaUpdate cu = this.criteriaBuilder.createUpdate(table);
        this.createQuery(cu.set(obj).where(this.idEquals(table, obj)));
    }

    @Override
    public void update(Table table, Object obj, Set<String> columns) throws MapperException {
        requireTable(table);
        CriteriaUpdate cu = this.criteriaBuilder.createUpdate(table);
        this.createQuery(cu.set(obj, columns).where(this.idEquals(table, obj)));
    }

    @Override
    public <T> T find(Table table, Object id) throws MapperException {
        requireTable(table);
        CriteriaSelect<T> cs = this.criteriaBuilder.createSelect(table);
        return this.createQuery(
                cs.select(
                        cs.where(this.criteriaBuilder.equal(table.id(), id))))
                .getSingleResult();
    }

    @Override
    public void remove(Table table, Object id) throws MapperException {
        requireTable(table);
        CriteriaDelete cd = this.criteriaBuilder.createDelete(table);
        this.createQuery(
                cd.where(this.criteriaBuilder.equal(table.id(), id)));
    }

    /** The predicate "id column = the id of obj", for an UPDATE of the row that obj stands for */
    private Predicate idEquals(Table table, Object obj) throws InvalidQueryException {
        if (obj == null) {
            throw new InvalidQueryException("Cannot update " + table.name() + " from a null object");
        }
        Object id;
        try {
            id = table.get(table.id()).get(obj);
        } catch (RuntimeException e) {
            throw new InvalidQueryException("Cannot read the id of " + table.name() + " from a "
                    + obj.getClass().getName(), e);
        }
        if (id == null) {
            throw new InvalidQueryException("Cannot update " + table.name() + ": the object has no id");
        }
        return this.criteriaBuilder.equal(table.id(), id);
    }

    @Override
    public <T> TypedQuery<T> createQuery(CriteriaSelect<T> cs) throws MapperException {
        Statement st = statementOf(cs);
        return this.createTypedQuery0(st, cs.table());
    }

    @Override
    public Query createQuery(CriteriaUpdate cu) throws MapperException {
        return this.createQuery0(statementOf(cu));
    }

    @Override
    public Query createQuery(CriteriaDelete cd) throws MapperException {
        return this.createQuery0(statementOf(cd));
    }

    @Override
    public Query createQuery(CriteriaInsert q) throws MapperException {
        return this.createQuery0(statementOf(q));
    }

    @Override
    public Query createQuery(String s, List<Object> obj) throws MapperException {
        return this.createQuery0(sql(s, obj));
    }

    @Override
    public <T> TypedQuery<T> createQuery(String s, List<Object> obj, Table table) throws MapperException {
        requireTable(table);
        return this.createTypedQuery0(sql(s, obj), table);
    }

    @Override
    public Query createQuery(String s, Object obj) throws MapperException {
        return this.createQuery0(sql(s, Arrays.asList(obj)));
    }

    @Override
    public <T> TypedQuery<T> createQuery(String s, Object obj, Table table) throws MapperException {
        requireTable(table);
        return this.createTypedQuery0(sql(s, Arrays.asList(obj)), table);
    }

    private <T> TypedQuery<T> createTypedQuery0(Statement st, Table table) throws MapperException {
        try {
            return this.queryExecutor.execute(st, table);
        } catch (QueryExecutorException e) {
            throw new MapperException(e);
        }
    }

    private Query createQuery0(Statement st) throws MapperException {
        try {
            return this.queryExecutor.executeUpdate(st);
        } catch (QueryExecutorException e) {
            throw new MapperException(e);
        }
    }

    private static void requireTable(Table table) throws InvalidQueryException {
        if (table == null) {
            throw new InvalidQueryException("The table is null");
        }
    }

    /** The statement of a criteria query, or an InvalidQueryException if it was built wrongly */
    private static Statement statementOf(BaseQuery query) throws InvalidQueryException {
        if (query == null) {
            throw new InvalidQueryException("The query is null");
        }
        if (query instanceof AbstractCommonQuery) {
            ((AbstractCommonQuery) query).validate();
        }
        try {
            return query.statement();
        } catch (RuntimeException e) {
            throw new InvalidQueryException("Cannot build the statement of " + query.getClass().getSimpleName(), e);
        }
    }

    private static Statement sql(String sql, List<Object> values) throws InvalidQueryException {
        if (sql == null) {
            throw new InvalidQueryException("The SQL text is null");
        }
        if (values == null) {
            throw new InvalidQueryException("The parameter list of \"" + sql + "\" is null");
        }
        return new StatementImpl(sql, values);
    }

}
