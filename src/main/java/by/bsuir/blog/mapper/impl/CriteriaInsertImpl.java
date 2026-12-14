package by.bsuir.blog.mapper.impl;

import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;

import by.bsuir.blog.mapper.CriteriaInsert;
import by.bsuir.blog.mapper.Entry;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaInsertException;

public class CriteriaInsertImpl
        extends AbstractCommonQuery
        implements CriteriaInsert {

    private InsertRoot insertRoot;

    public static CriteriaInsert getCriteria(Table table) throws CriteriaInsertException {
        if (table == null) {
            throw new CriteriaInsertException("Table is null");
        }
        return new CriteriaInsertImpl(table);
    }

    private CriteriaInsertImpl(Table table) {
        this.insertRoot = new InsertRoot(table);
    }

    @Override
    protected String missingPart() {
        return this.insertRoot.queryPartMap().containsKey(SQLStatement.VALUES) ? null
                : "values(...) was not called on the INSERT into " + this.insertRoot.table.name();
    }

    private static class InsertRoot
            extends AbstractRoot {

        private static final Comparator<String> c = new StatementPatternComparator() {

            {
                pattern.put(SQLStatement.INSERT_INTO, 1);
                pattern.put(SQLStatement.VALUES, 2);
            }

        };

        private InsertRoot(Table table) {
            super(c, table);
        }

        private void insert(String exp) {
            Entry e = new EntryImpl(exp);
            this.queryMap.put(SQLStatement.INSERT_INTO, e);
        }

        private void values(String exp, List<Object> vals) {
            EntryImpl e = new EntryImpl(exp, vals);
            super.queryMap.put(SQLStatement.VALUES, e);
        }

    }

    @Override
    public Statement statement() {
        return this.parseValid(this.insertRoot);
    }

    /**
     * Inserts every column except the id, which the database generates. A null {@code obj}, or a null
     * value for a column that is not nullable, makes the query invalid (see {@link AbstractCommonQuery}).
     */
    @Override
    public CriteriaInsert values(Object obj) {

        Table t = this.insertRoot.table;
        if (obj == null) {
            this.reject("Cannot insert a null object into " + t.name());
            return this;
        }

        StringBuilder insert = new StringBuilder(t.name()).append("(");
        StringBuilder values = new StringBuilder("(");
        List<Object> vals = new LinkedList<>();

        for (String c : t.columns()) {
            if (c.equals(t.id())) {
                continue;
            }
            vals.add(this.valueOf(t, c, obj));
            insert.append(c).append(",");
            values.append("?,");
        }

        insert.replace(insert.length() - 1, insert.length(), ")");
        values.replace(values.length() - 1, values.length(), ")");

        this.insertRoot.insert(insert.toString());
        this.insertRoot.values(values.toString(), vals);

        return this;
    }

}
