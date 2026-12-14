package by.bsuir.blog.mapper.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import by.bsuir.blog.mapper.Query;
import by.bsuir.blog.mapper.QueryExecutor;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.TypedQuery;
import by.bsuir.blog.mapper.exception.QueryExecutorException;

/**
 * A {@link QueryExecutor} that runs nothing: it records every statement and answers with an empty
 * result and the generated key 42, or with {@link #failure} if that is set.
 */
final class RecordingExecutor
        implements QueryExecutor {

    final List<Statement> statements = new ArrayList<>();
    QueryExecutorException failure;

    @Override
    public Query executeUpdate(Statement st) throws QueryExecutorException {
        return this.execute(st, null);
    }

    @Override
    public <T> TypedQuery<T> execute(Statement st, Table table) throws QueryExecutorException {
        this.statements.add(st);
        if (this.failure != null) {
            throw this.failure;
        }
        return new TypedQuery<T>() {
            @Override
            public long generatedKey() {
                return 42L;
            }

            @Override
            public int updatedRows() {
                return 0;
            }

            @Override
            public T getSingleResult() {
                return null;
            }

            @Override
            public List<T> getResultList() {
                return Collections.emptyList();
            }
        };
    }

    /** The SQL text of the only statement run */
    String onlySql() {
        if (this.statements.size() != 1) {
            throw new AssertionError("expected one statement, got " + this.statements.size());
        }
        return this.statements.get(0).statement();
    }

    /** The parameters of the only statement run */
    List<Object> onlyValues() {
        this.onlySql();
        return this.statements.get(0).statementValue();
    }

}
