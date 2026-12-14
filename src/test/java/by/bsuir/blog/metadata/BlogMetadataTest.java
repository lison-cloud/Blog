package by.bsuir.blog.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.CountRow;
import by.bsuir.blog.entities.LikeCountRow;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.entities.PostTagRow;
import by.bsuir.blog.entities.QueuedCommentRow;
import by.bsuir.blog.entities.SessionRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.mapper.Field;
import by.bsuir.blog.mapper.Table;

/**
 * Checks the tables of {@link BlogMetadata} against the schema in create.sql: the same columns, the
 * same nullability, and a Java field that can hold NULL wherever the column allows it (review D2);
 * and that every column of a projection is a column of the schema or computed by its query.
 */
class BlogMetadataTest {

    private static final Path CREATE_SQL = Paths.get("src/main/sql/create.sql");

    private static final List<Class<?>> PERSISTED_CLASSES = Arrays.asList(UserEntity.class, PostEntity.class,
            PostCommentEntity.class, UserRole.class, UserInfo.class, Tag.class, Category.class,
            WriterRequestEntity.class);

    private static final List<Class<?>> PROJECTION_CLASSES = Arrays.asList(PostRow.class, PostTagRow.class,
            QueuedCommentRow.class, WriterRequest.class,
            CountRow.class, LikeCountRow.class, Reactions.class, AccountRow.class, TagCount.class, UserSummary.class, AuthorCounts.class,
            SessionRow.class);

    /** Result columns of the projections that are computed in the query, not read from a table */
    private static final List<String> COMPUTED_COLUMNS = Arrays.asList("total", "posts", "comments", "likes", "liked", "saved");

    private static final Pattern CREATE_TABLE = Pattern.compile("CREATE TABLE (\\w+) \\((.*?)\\) ENGINE",
            Pattern.DOTALL);
    private static final Pattern COLUMN = Pattern.compile("^\\s*(\\w+) (BIGINT|INT|VARCHAR|CHAR|TEXT|BOOLEAN|DATETIME)\\b(.*)$");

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
            Table table = new BlogMetadata().entityTable(persisted);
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
            Table table = new BlogMetadata().entityTable(persisted);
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
    void testEveryTableHasAnIdColumnThatMayNotBeNull() {
        for (Class<?> persisted : PERSISTED_CLASSES) {
            Table table = new BlogMetadata().entityTable(persisted);
            assertNotNull(table.id(), table.name());
            assertTrue(table.columns().contains(table.id()), table.name());
            assertFalse(table.get(table.id()).isNull(), table.name());
        }
    }

    @Test
    void testEveryProjectionColumnIsAColumnOfTheSchemaOrComputed() throws IOException {
        // a misspelt column of a projection would otherwise show only when its query runs
        Set<String> schemaColumns = new TreeSet<>();
        for (Map<String, Boolean> columns : schema().values()) {
            schemaColumns.addAll(columns.keySet());
        }
        for (Class<?> projection : PROJECTION_CLASSES) {
            Table table = new BlogMetadata().entityTable(projection);
            assertNull(table.id(), table.name() + " is read only");
            for (String column : table.columns()) {
                assertTrue(schemaColumns.contains(column) || COMPUTED_COLUMNS.contains(column),
                        table.name() + "." + column);
            }
            assertNotNull(table.constructor().newInstance(), table.name());
        }
    }

    @Test
    void testTheSchemaWasRead() throws IOException {
        // guards the two tests above against a regular expression that silently matches nothing
        Map<String, Map<String, Boolean>> schema = schema();
        assertEquals(12, schema.size());
        assertTrue(schema.get("user").get("u_ui_id"));
        assertEquals(Boolean.FALSE, schema.get("post").get("p_published"));
        assertTrue(schema.get("writer_request").get("wr_reason"));
        assertEquals(Boolean.FALSE, schema.get("post_comment").get("pc_approved"));
        assertEquals(Boolean.FALSE, schema.get("post").get("p_lang"));
        assertEquals(Boolean.FALSE, schema.get("http_session").get("hs_id"));
        assertEquals(Boolean.FALSE, schema.get("http_session").get("hs_expiresAt"));
    }

}
