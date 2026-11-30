package by.bsuir.blog.metadata.impl;

import java.util.LinkedHashMap;
import java.util.Map;

import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Table;

/** The columns of {@link PostRow}: those of {@code post}, then {@code u_login}, {@code c_title}, {@code c_slug} */
public class PostRowMetadata
        extends ProjectionTable<PostRow> {

    public PostRowMetadata() {
        super("post list row", PostRow::new, fields());
    }

    private static Map<String, Field> fields() {
        Map<String, Field> fields = new LinkedHashMap<>();
        // PostRow is a PostEntity, so the fields of the post table read and write it as they are
        Table post = new PostEntityMetadata();
        for (String column : post.columns()) {
            fields.put(column, post.get(column));
        }
        fields.put("u_login", new DefaultField<>(PostRow::getUserLogin, PostRow::setUserLogin, String.class, false));
        fields.put("c_title",
                new DefaultField<>(PostRow::getCategoryTitle, PostRow::setCategoryTitle, String.class, false));
        fields.put("c_slug", new DefaultField<>(PostRow::getCategorySlug, PostRow::setCategorySlug, String.class, false));
        return fields;
    }
}
