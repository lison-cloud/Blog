package by.bsuir.blog.metadata.impl;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import by.bsuir.blog.mapper.Constructor;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.NoSuchColumnException;

/**
 * The result columns of a read-only query that spans tables or computes values (a join, a count),
 * mapped onto a class of its own: the {@link Table} that {@code EntityManager.createQuery(sql,
 * values, table)} needs to read such rows. The query must name its columns as here (with {@code AS}
 * where they are computed). It has no table in the schema and no id, so it cannot be used to insert,
 * update, find or remove anything.
 */
public class ProjectionTable<T>
        implements Table {

    private final String name;
    private final Constructor<T> constructor;
    private final Map<String, Field> fields;

    /**
     * @param name
     *            what the rows are, for error messages
     * @param fields
     *            column label to field; the map is copied
     */
    protected ProjectionTable(String name, Constructor<T> constructor, Map<String, Field> fields) {
        this.name = name;
        this.constructor = constructor;
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    @Override
    public String name() {
        return this.name;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Field<Object, Object> get(String field) {
        return this.fields.get(field);
    }

    @Override
    public String getColumn(String column) {
        if (!this.fields.containsKey(column)) {
            throw new NoSuchColumnException(column);
        }
        return column;
    }

    /** None: a projection has no id column */
    @Override
    public String id() {
        return null;
    }

    @Override
    public Set<String> columns() {
        return this.fields.keySet();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <C> Constructor<C> constructor() {
        return (Constructor<C>) this.constructor;
    }
}
