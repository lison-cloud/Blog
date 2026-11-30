package by.bsuir.blog.metadata.impl;

import java.util.LinkedHashMap;
import java.util.Map;

import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.mapper.Field;

/** The one column of {@link CountRow}: {@code total}, as in {@code SELECT COUNT(*) AS total} */
public class CountRowMetadata
        extends ProjectionTable<CountRow> {

    public CountRowMetadata() {
        super("count", CountRow::new, fields());
    }

    private static Map<String, Field> fields() {
        Map<String, Field> fields = new LinkedHashMap<>();
        fields.put("total", new DefaultField<>(CountRow::getTotal, CountRow::setTotal, Long.class, false));
        return fields;
    }
}
