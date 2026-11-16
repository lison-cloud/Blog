package by.bsuir.blog.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Table;

/**
 * Checks the metadata classes against the schema in create.sql: the same columns, the same
 * nullability, and a Java field that can hold NULL wherever the column allows it (review D2).
 */
class BlogMetadataTest {

    private static final Path CREATE_SQL = Paths.get("src/main/resources/create.sql");

    private static final List<Class<?>> PERSISTED_CLASSES = Arrays.asList(UserEntity.class, PostEntity.class,
            PostCommentEntity.class, UserRole.class, UserInfo.class, Tag.class, Category.class);

    private static final Pattern CREATE_TABLE = Pattern.compile("CREATE TABLE (\\w+) \\((.*?)\\) ENGINE",
            Pattern.DOTALL);
    private static final Pattern COLUMN = Pattern.compile("^\\s*(\\w+) (BIGINT|VARCHAR|TEXT|BOOLEAN|DATETIME)\\b(.*)$");

    /** Column name to "may be NULL", per table, read from create.sql */
    private static Map<String, Map<String, Boolean>> schema() throws IOException {
        String sql = new String(Files.readAllBytes(CREATE_SQL), StandardCharsets.UTF_8);
        Map<String, Map<String, Boolean>> tables = new HashMap<>();
        Matcher table = CREATE_TABLE.matcher(sql);
        while (table.find()) {
            Map<String, Boolean> columns = new TreeMap<>();
            for (String line : table.group(2).split("\n")) {
                Matcher column = COLUMN.matcher(line);
                if (column.matches()) {
                    columns.put(column.group(1), !column.group(3).contains("NOT NULL"));
                }
            }
            tables.put(table.group(1), columns);
        }
        return tables;
    }

    @Test
    void testEveryTableHasTheColumnsAndNullabilityOfTheSchema() throws IOException {
        Map<String, Map<String, Boolean>> schema = schema();

        for (Class<?> persisted : PERSISTED_CLASSES) {
            Table table = BlogMetadata.newInstance().entityTable(persisted);
            Map<String, Boolean> columns = schema.get(table.name());
            assertNotNull(columns, "create.sql has no table " + table.name());

            Map<String, Boolean> metadata = new TreeMap<>();
            for (String column : table.columns()) {
                metadata.put(column, table.get(column).isNull());
            }
            assertEquals(columns, metadata, "columns of " + table.name() + " (name = may be NULL)");
        }
    }

    @Test
    void testEveryNullableColumnCanBeReadAsNull() {
        for (Class<?> persisted : PERSISTED_CLASSES) {
            Table table = BlogMetadata.newInstance().entityTable(persisted);
            for (String column : table.columns()) {
                Field<Object, Object> field = table.get(column);
                if (!field.isNull()) {
                    continue;
                }
                Object row = table.constructor().newInstance();
                // a primitive field would throw a NullPointerException here
                field.set(row, null);
                assertNull(field.get(row), table.name() + "." + column);
            }
        }
    }

    @Test
    void testTheSchemaWasRead() throws IOException {
        // guards the two tests above against a regular expression that silently matches nothing
        Map<String, Map<String, Boolean>> schema = schema();
        assertEquals(8, schema.size());
        assertTrue(schema.get("user").get("u_ui_id"));
        assertEquals(Boolean.FALSE, schema.get("post").get("p_published"));
    }

}
