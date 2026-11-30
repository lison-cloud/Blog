package by.bsuir.blog.metadata.impl;

import java.util.LinkedHashMap;
import java.util.Map;

import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.mapper.Field;

/** The columns of {@link PostTagRow}: {@code pt_p_id} and {@code t_title} */
public class PostTagRowMetadata
        extends ProjectionTable<PostTagRow> {

    public PostTagRowMetadata() {
        super("post tag row", PostTagRow::new, fields());
    }

    private static Map<String, Field> fields() {
        Map<String, Field> fields = new LinkedHashMap<>();
        fields.put("pt_p_id", new DefaultField<>(PostTagRow::getPostId, PostTagRow::setPostId, Long.class, false));
        fields.put("t_title", new DefaultField<>(PostTagRow::getTagTitle, PostTagRow::setTagTitle, String.class, false));
        return fields;
    }
}
