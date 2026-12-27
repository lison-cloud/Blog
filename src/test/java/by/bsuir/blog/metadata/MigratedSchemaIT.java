package by.bsuir.blog.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.repository.IntegrationDatabase;

/**
 * The tables of {@link BlogMetadata} against the schema the migration runner has built on MySQL,
 * read from {@code information_schema}: what {@link BlogMetadataTest} checks against the scripts'
 * text, here for whatever statements a script uses.
 */
class MigratedSchemaIT {

    @Test
    void testEveryTableHasTheColumnsAndNullabilityOfTheMigratedSchema() throws Exception {
        IntegrationDatabase.fresh().close();
        Map<String, Map<String, Boolean>> schema = new HashMap<>();
        try (Connection root = IntegrationDatabase.root(); Statement st = root.createStatement();
                ResultSet rs = st.executeQuery("SELECT table_name, column_name, is_nullable FROM "
                        + "information_schema.columns WHERE table_schema = 'blog'")) {
            while (rs.next()) {
                schema.computeIfAbsent(rs.getString(1), table -> new TreeMap<>()).put(rs.getString(2),
                        rs.getString(3).equals("YES"));
            }
        }

        for (Class<?> persisted : BlogMetadataTest.PERSISTED_CLASSES) {
            Table table = new BlogMetadata().entityTable(persisted);
            Map<String, Boolean> columns = schema.get(table.name());
            assertNotNull(columns, "the migrated schema has no table " + table.name());
            Map<String, Boolean> metadata = new TreeMap<>();
            for (String column : table.columns()) {
                metadata.put(column, table.get(column).isNull());
            }
            assertEquals(columns, metadata, "columns of " + table.name() + " (name = may be NULL)");
        }
        // and the scripts' text says the same as the server
        assertEquals(BlogMetadataTest.schemaOfTheMigrations(), withoutSchemaVersion(schema));
    }

    private static Map<String, Map<String, Boolean>> withoutSchemaVersion(Map<String, Map<String, Boolean>> schema) {
        Map<String, Map<String, Boolean>> tables = new HashMap<>(schema);
        tables.remove("schema_version");
        return tables;
    }

}
