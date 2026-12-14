package by.bsuir.blog.metadata;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import by.bsuir.blog.mapper.Constructor;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Getter;
import by.bsuir.blog.mapper.Setter;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.NoSuchColumnException;

/**
 * Builds the {@link Table} that maps a class onto the columns of a table, one column at a time, with
 * the getter and setter that read and write it and the Java type of its values. Nothing is found by
 * reflection: every column names its accessors, and the compiler checks that they belong to the class
 * and agree with the type.
 *
 * <pre>
 * Table post = TableBuilder.of("post", PostEntity::new)
 *         .id("p_id", PostEntity::getId, PostEntity::setId, Long.class)
 *         .column("p_title", PostEntity::getTitle, PostEntity::setTitle, String.class)
 *         .nullable("p_content", PostEntity::getContent, PostEntity::setContent, String.class)
 *         .build();
 * </pre>
 *
 * A table built without {@link #id} is a projection: the result columns of a read-only query that
 * spans tables or computes values (a join, a count), which {@code EntityManager.createQuery(sql,
 * values, table)} reads into objects of their own. The query must name its columns as the projection
 * does (with {@code AS} where they are computed). A projection has no table in the schema and no id,
 * so it cannot be used to insert, update, find or remove anything; its name only says what the rows
 * are, for error messages.
 *
 * @param <T>
 *            the class whose objects hold the rows
 */
public final class TableBuilder<T> {

    private final String name;
    private final Constructor<T> constructor;
    /** Column name to field, in the order the columns were added */
    private final Map<String, Field<?, ?>> fields = new LinkedHashMap<>();
    private String id;

    private TableBuilder(String name, Constructor<T> constructor) {
        this.name = name;
        this.constructor = constructor;
    }

    /**
     * @param name
     *            the table's name in the schema, or for a projection what its rows are
     * @param constructor
     *            makes an empty object for each row read
     */
    public static <T> TableBuilder<T> of(String name, Constructor<T> constructor) {
        return new TableBuilder<>(name, constructor);
    }

    /** The primary key column, which may not be NULL; at most one per table */
    public <V> TableBuilder<T> id(String column, Getter<T, V> getter, Setter<T, V> setter, Class<V> type) {
        if (this.id != null) {
            throw new IllegalStateException(this.name + " already has the id " + this.id);
        }
        this.add(column, new ColumnField<>(getter, setter, type, false));
        this.id = column;
        return this;
    }

    /** A column that may not be NULL ({@code NOT NULL} in the schema) */
    public <V> TableBuilder<T> column(String column, Getter<T, V> getter, Setter<T, V> setter, Class<V> type) {
        return this.add(column, new ColumnField<>(getter, setter, type, false));
    }

    /** A column that may be NULL; its field must be able to hold null, so a wrapper type, never a primitive */
    public <V> TableBuilder<T> nullable(String column, Getter<T, V> getter, Setter<T, V> setter, Class<V> type) {
        return this.add(column, new ColumnField<>(getter, setter, type, true));
    }

    /**
     * Every column of another table, its id as an ordinary column, for a projection whose class extends
     * that table's class (a post list row is a post with its author's login and its category), so that
     * the other table's getters and setters work on it
     */
    public TableBuilder<T> columnsOf(Table table) {
        for (String column : table.columns()) {
            this.add(column, table.get(column));
        }
        return this;
    }

    private TableBuilder<T> add(String column, Field<?, ?> field) {
        if (column == null || column.isEmpty()) {
            throw new IllegalArgumentException("a column of " + this.name + " has no name");
        }
        if (this.fields.containsKey(column)) {
            throw new IllegalArgumentException(this.name + " already has the column " + column);
        }
        this.fields.put(column, field);
        return this;
    }

    /** The table, which never changes afterwards; the builder can be thrown away */
    public Table build() {
        return new BuiltTable<>(this.name, this.id, this.constructor, this.fields);
    }

    /** One column: how to read and write its value on an object, the value's type, and whether it may be NULL */
    private static final class ColumnField<U, V>
            implements Field<U, V> {

        private final Getter<U, V> getter;
        private final Setter<U, V> setter;
        private final Class<V> type;
        private final boolean nullable;

        ColumnField(Getter<U, V> getter, Setter<U, V> setter, Class<V> type, boolean nullable) {
            this.getter = getter;
            this.setter = setter;
            this.type = type;
            this.nullable = nullable;
        }

        @Override
        public V get(U object) {
            return this.getter.get(object);
        }

        @Override
        public void set(U object, V value) {
            this.setter.set(object, value);
        }

        @Override
        public Class<V> fClass() {
            return this.type;
        }

        /** Whether the column may be NULL */
        @Override
        public boolean isNull() {
            return this.nullable;
        }
    }

    /** What {@link #build} returns: an immutable copy of what was added */
    private static final class BuiltTable<T>
            implements Table {

        private final String name;
        /** The primary key column; null for a projection */
        private final String id;
        private final Constructor<T> constructor;
        private final Map<String, Field<?, ?>> fields;

        BuiltTable(String name, String id, Constructor<T> constructor, Map<String, Field<?, ?>> fields) {
            this.name = name;
            this.id = id;
            this.constructor = constructor;
            this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        }

        @Override
        public String name() {
            return this.name;
        }

        /** The field of the column; null if there is no such column */
        @Override
        @SuppressWarnings("unchecked")
        public Field<Object, Object> get(String column) {
            // the mapper hands each field objects of this table's class and values of the field's type
            return (Field<Object, Object>) this.fields.get(column);
        }

        /** The column name itself, once it is known to be a column of this table */
        @Override
        public String getColumn(String column) {
            if (column == null) {
                throw new NullPointerException("column is null");
            } else if (column.isEmpty()) {
                throw new IllegalArgumentException("column is zero length");
            } else if (!this.fields.containsKey(column)) {
                throw new NoSuchColumnException(column);
            }
            return column;
        }

        @Override
        public String id() {
            return this.id;
        }

        /** The columns in the order they were added; unmodifiable */
        @Override
        public Set<String> columns() {
            return this.fields.keySet();
        }

        @Override
        @SuppressWarnings("unchecked")
        public <C> Constructor<C> constructor() {
            return (Constructor<C>) this.constructor;
        }

        @Override
        public String toString() {
            return this.name + " " + this.fields.keySet();
        }
    }
}
