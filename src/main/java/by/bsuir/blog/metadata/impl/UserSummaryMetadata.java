package by.bsuir.blog.metadata.impl;

import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;

import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.mapper.Field;

/**
 * The columns of {@link UserSummary}: {@code u_id}, {@code u_login}, {@code u_email}, {@code ur_role},
 * {@code ui_registeredAt} (NULL for a user without a user_info row), and the counts {@code posts} and
 * {@code comments}
 */
public class UserSummaryMetadata
        extends ProjectionTable<UserSummary> {

    public UserSummaryMetadata() {
        super("user summary", UserSummary::new, fields());
    }

    private static Map<String, Field> fields() {
        Map<String, Field> fields = new LinkedHashMap<>();
        fields.put("u_id", new DefaultField<>(UserSummary::getId, UserSummary::setId, Long.class, false));
        fields.put("u_login", new DefaultField<>(UserSummary::getLogin, UserSummary::setLogin, String.class, false));
        fields.put("u_email", new DefaultField<>(UserSummary::getEmail, UserSummary::setEmail, String.class, false));
        fields.put("ur_role", new DefaultField<>(UserSummary::getRole, UserSummary::setRole, String.class, false));
        fields.put("ui_registeredAt", new DefaultField<>(UserSummary::getRegisteredAt, UserSummary::setRegisteredAt,
                Timestamp.class, true));
        fields.put("posts", new DefaultField<>(UserSummary::getPosts, UserSummary::setPosts, Long.class, false));
        fields.put("comments",
                new DefaultField<>(UserSummary::getComments, UserSummary::setComments, Long.class, false));
        return fields;
    }
}
