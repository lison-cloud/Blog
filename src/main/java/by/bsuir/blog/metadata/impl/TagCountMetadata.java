package by.bsuir.blog.metadata.impl;

import java.util.LinkedHashMap;
import java.util.Map;

import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.mapper.Field;

/** The columns of {@link TagCount}: {@code t_id}, {@code t_title} and {@code posts}, a {@code COUNT} */
public class TagCountMetadata
        extends ProjectionTable<TagCount> {

    public TagCountMetadata() {
        super("tag with post count", TagCount::new, fields());
    }

    private static Map<String, Field> fields() {
        Map<String, Field> fields = new LinkedHashMap<>();
        fields.put("t_id", new DefaultField<>(TagCount::getId, TagCount::setId, Long.class, false));
        fields.put("t_title", new DefaultField<>(TagCount::getTitle, TagCount::setTitle, String.class, false));
        fields.put("posts", new DefaultField<>(TagCount::getPosts, TagCount::setPosts, Long.class, false));
        return fields;
    }
}
