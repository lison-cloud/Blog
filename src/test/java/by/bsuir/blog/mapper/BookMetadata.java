package by.bsuir.blog.mapper;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import by.bsuir.blog.mapper.exception.NoSuchColumnException;
import by.bsuir.blog.metadata.impl.DefaultField;

/**
 * Hand-written {@link Table} for the test-only table {@code book}, built like the
 * classes in {@code metadata/impl}. A {@link LinkedHashMap} keeps the column order
 * fixed, so the generated SQL text can be compared exactly.
 */
public class BookMetadata
        implements Table {

    private static final String TABLE = "book";

    private static final String ID_FIELD = "b_id";

    private final Map<String, Field<Object, Object>> fields = new LinkedHashMap<>();

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public BookMetadata() {
        put(ID_FIELD, new DefaultField<>(Book::getId, Book::setId, Long.class, false));
        put("b_title", new DefaultField<>(Book::getTitle, Book::setTitle, String.class, false));
        put("b_pages", new DefaultField<>(Book::getPages, Book::setPages, Integer.class, true));
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private void put(String column, Field field) {
        fields.put(column, field);
    }

    @Override
    public String name() {
        return TABLE;
    }

    @Override
    public Field<Object, Object> get(String field) {
        return fields.get(field);
    }

    @Override
    public String getColumn(String column) {
        if (!fields.containsKey(column)) {
            throw new NoSuchColumnException(column);
        }
        return column;
    }

    @Override
    public String id() {
        return ID_FIELD;
    }

    @Override
    public Set<String> columns() {
        return Collections.unmodifiableSet(fields.keySet());
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Constructor<T> constructor() {
        return () -> (T) new Book();
    }
}
