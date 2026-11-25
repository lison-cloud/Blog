package by.bsuir.blog.mapper.impl;

import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;

import by.bsuir.blog.mapper.CriteriaUpdate;
import by.bsuir.blog.mapper.Entry;
import by.bsuir.blog.mapper.Predicate;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaUpdateException;

public class CriteriaUpdateImpl
        extends AbstractQueryImpl
        implements CriteriaUpdate {

    private UpdateRoot updateRoot;

    private CriteriaUpdateImpl(Table table) {
        this.updateRoot = new UpdateRoot(table);
        this.updateRoot.update();
    }

    public static CriteriaUpdate criteria(Table table) throws CriteriaUpdateException {
        if (table == null) {
            throw new CriteriaUpdateException("Table is null");
        }
        return new CriteriaUpdateImpl(table);
    }

    private static class UpdateRoot
            extends AbstractRoot {

        private static Comparator<String> c = new StatementPatternComparator() {
            {
                pattern.put(SQLStatement.UPDATE, 1);
                pattern.put(SQLStatement.SET, 2);
                pattern.put(SQLStatement.WHERE, 3);
            }
        };

        private UpdateRoot(Table table) {
            super(c, table);
        }

        private void update() {
            Entry e = new EntryImpl(table.name());
            this.queryMap.put(SQLStatement.UPDATE, e);
        }

        private void set(String exp, List<Object> values) {
            EntryImpl e = new EntryImpl(exp, values);
            this.queryMap.put(SQLStatement.SET, e);
        }

        private void where(String exp, Object value) {
            EntryImpl e = new EntryImpl(exp, value);
            this.queryMap.put(SQLStatement.WHERE, e);
        }

    }

    @Override
    public Statement statement() {
        return this.parseValid(this.updateRoot);
    }

    @Override
    protected String missingPart() {
        return this.updateRoot.queryPartMap().containsKey(SQLStatement.SET) ? null
                : "set(...) was not called on the UPDATE of " + this.updateRoot.table.name();
    }

    /**
     * Sets every column except the id from {@code obj}. The id identifies the row (in the WHERE
     * clause) and is never changed by an UPDATE. A null {@code obj}, or a null value for a column
     * that is not nullable, makes the query invalid (see {@link AbstractCommonQuery}).
     */
    @Override
    public CriteriaUpdate set(Object obj) {

        Table t = this.updateRoot.table;
        if (obj == null) {
            this.reject("Cannot update " + t.name() + " from a null object");
            return this;
        }

        List<Object> vals = new LinkedList<>();
        StringBuilder b = new StringBuilder();

        for (String c : t.columns()) {
            if (c.equals(t.id())) {
                continue;
            }
            vals.add(this.valueOf(t, c, obj));
            b.append(c).append("=?,");
        }

        b.deleteCharAt(b.length() - 1);
        this.updateRoot.set(b.toString(), vals);

        return this;
    }

    @Override
    public CriteriaUpdate where(Predicate expression) {
        if (expression == null) {
            this.reject("The WHERE predicate of the UPDATE of " + this.updateRoot.table.name() + " is null");
            return this;
        }
        this.updateRoot.where(expression.predicate(), expression.value());
        return this;
    }

}
