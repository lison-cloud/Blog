package by.bsuir.blog.metadata.impl;

import java.util.LinkedHashMap;
import java.util.Map;

import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.mapper.Field;

/** The columns of {@link AccountRow}: {@code u_id}, {@code u_login}, {@code u_passwordHash}, {@code ur_role} */
public class AccountRowMetadata
        extends ProjectionTable<AccountRow> {

    public AccountRowMetadata() {
        super("account", AccountRow::new, fields());
    }

    private static Map<String, Field> fields() {
        Map<String, Field> fields = new LinkedHashMap<>();
        fields.put("u_id", new DefaultField<>(AccountRow::getId, AccountRow::setId, Long.class, false));
        fields.put("u_login", new DefaultField<>(AccountRow::getLogin, AccountRow::setLogin, String.class, false));
        fields.put("u_passwordHash",
                new DefaultField<>(AccountRow::getPasswordHash, AccountRow::setPasswordHash, String.class, false));
        fields.put("ur_role", new DefaultField<>(AccountRow::getRole, AccountRow::setRole, String.class, false));
        return fields;
    }
}
