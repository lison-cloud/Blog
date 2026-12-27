package by.bsuir.blog.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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
import by.bsuir.blog.migrate.MigrationException;
import by.bsuir.blog.migrate.MigrationScript;
import by.bsuir.blog.migrate.MigrationScripts;
import by.bsuir.blog.migrate.SqlStatements;

/**
 * Checks the tables of {@link BlogMetadata} against the schema the migration scripts build
 * ({@code db/migrations}, read in order: each {@code CREATE TABLE}, and the column changes of
 * {@code ALTER TABLE} and {@code DROP TABLE}): the same columns, the same nullability, and a Java
 * field that can hold NULL wherever the column allows it (review D2); and that every column of a
 * projection is a column of the schema or computed by its query. {@code MigratedSchemaIT} checks the
 * same against the database the runner has built.
 */
class BlogMetadataTest {

    static final List<Class<?>> PERSISTED_CLASSES = Arrays.asList(UserEntity.class, PostEntity.class,
            PostCommentEntity.class, UserRole.class, UserInfo.class, Tag.class, Category.class,
            WriterRequestEntity.class);

    private static final List<Class<?>> PROJECTION_CLASSES = Arrays.asList(PostRow.class, PostTagRow.class,
            QueuedCommentRow.class, WriterRequest.class,
            CountRow.class, LikeCountRow.class, Reactions.class, AccountRow.class, TagCount.class, UserSummary.class, AuthorCounts.class,
            SessionRow.class);

    /** Result columns of the projections that are computed in the query, not read from a table */
    private static final List<String> COMPUTED_COLUMNS = Arrays.asList("total", "posts", "comments", "likes", "liked", "saved");

    private static final Pattern CREATE_TABLE = Pattern.compile("CREATE TABLE (?:IF NOT EXISTS )?`?(\\w+)`? \\((.*)\\)\\s*ENGINE.*",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final Pattern ALTER_TABLE = Pattern.compile("ALTER TABLE `?(\\w+)`?\\s+(.*)",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final Pattern DROP_TABLE = Pattern.compile("DROP TABLE (?:IF EXISTS )?`?(\\w+)`?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TYPES = Pattern.compile("(BIGINT|INT|VARCHAR|CHAR|TEXT|BOOLEAN|DATETIME)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COLUMN = Pattern.compile("^\\s*(\\w+) " + TYPES.pattern() + "(.*)$",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    /** An ALTER TABLE clause that changes a column: ADD, MODIFY, CHANGE, DROP or RENAME COLUMN */
    private static final Pattern ADD_OR_MODIFY = Pattern.compile("(?:ADD|MODIFY)(?: COLUMN)? (\\w+ .*)",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final Pattern CHANGE = Pattern.compile("CHANGE(?: COLUMN)? (\\w+) (\\w+ .*)",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final Pattern DROP_COLUMN = Pattern.compile("DROP(?: COLUMN)? (\\w+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern RENAME_COLUMN = Pattern.compile("RENAME COLUMN (\\w+) TO (\\w+)",
            Pattern.CASE_INSENSITIVE);
    /** DROP clauses that name no column */
    private static final Pattern DROP_OTHER = Pattern.compile("DROP (?:INDEX|KEY|FOREIGN KEY|PRIMARY KEY|CONSTRAINT|CHECK)\\b.*",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    /** Column name to "may be NULL", per table, built by the application's migration scripts */
    static Map<String, Map<String, Boolean>> schemaOfTheMigrations() throws MigrationException {
        List<String> scripts = new ArrayList<>();
        for (MigrationScript script : MigrationScripts.load()) {
            scripts.add(script.sql());
        }
        return schema(scripts);
    }

    /** Column name to "may be NULL", per table, after the scripts in order */
    static Map<String, Map<String, Boolean>> schema(List<String> scripts) {
        Map<String, Map<String, Boolean>> tables = new HashMap<>();
        for (String script : scripts) {
            for (String statement : SqlStatements.split(script)) {
                Matcher create = CREATE_TABLE.matcher(statement);
                Matcher alter = ALTER_TABLE.matcher(statement);
                Matcher drop = DROP_TABLE.matcher(statement);
                if (create.matches()) {
                    Map<String, Boolean> columns = new TreeMap<>();
                    for (String line : create.group(2).split("\n")) {
                        column(columns, line);
                    }
                    tables.put(create.group(1), columns);
                } else if (alter.matches()) {
                    Map<String, Boolean> columns = tables.get(alter.group(1));
                    assertNotNull(columns, "ALTER TABLE of a table no script has created: " + alter.group(1));
                    for (String clause : clauses(alter.group(2))) {
                        alter(columns, clause.strip());
                    }
                } else if (drop.matches()) {
                    tables.remove(drop.group(1));
                }
            }
        }
        return tables;
    }

    private static void column(Map<String, Boolean> columns, String definition) {
        Matcher column = COLUMN.matcher(definition);
        if (column.matches()) {
            columns.put(column.group(1), !column.group(3).toUpperCase(Locale.ROOT).contains("NOT NULL"));
        }
    }

    private static void alter(Map<String, Boolean> columns, String clause) {
        Matcher addOrModify = ADD_OR_MODIFY.matcher(clause);
        Matcher change = CHANGE.matcher(clause);
        Matcher dropColumn = DROP_COLUMN.matcher(clause);
        Matcher rename = RENAME_COLUMN.matcher(clause);
        if (DROP_OTHER.matcher(clause).matches()) {
            return;
        }
        if (addOrModify.matches()) {
            // ADD INDEX, ADD FOREIGN KEY and the like have no column type and change nothing here
            column(columns, addOrModify.group(1));
        } else if (change.matches()) {
            columns.remove(change.group(1));
            column(columns, change.group(2));
        } else if (dropColumn.matches()) {
            columns.remove(dropColumn.group(1));
        } else if (rename.matches()) {
            columns.put(rename.group(2), columns.remove(rename.group(1)));
        }
    }

    /** The clauses of an ALTER TABLE, split at the commas outside parentheses */
    private static List<String> clauses(String text) {
        List<String> clauses = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            } else if (c == ',' && depth == 0) {
                clauses.add(text.substring(start, i));
                start = i + 1;
            }
        }
        clauses.add(text.substring(start));
        return clauses;
    }

    @Test
    void testEveryTableHasTheColumnsAndNullabilityOfTheSchema() throws MigrationException {
        Map<String, Map<String, Boolean>> schema = schemaOfTheMigrations();

        for (Class<?> persisted : PERSISTED_CLASSES) {
            Table table = new BlogMetadata().entityTable(persisted);
            Map<String, Boolean> columns = schema.get(table.name());
            assertNotNull(columns, "no migration creates the table " + table.name());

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
    void testEveryProjectionColumnIsAColumnOfTheSchemaOrComputed() throws MigrationException {
        // a misspelt column of a projection would otherwise show only when its query runs
        Set<String> schemaColumns = new TreeSet<>();
        for (Map<String, Boolean> columns : schemaOfTheMigrations().values()) {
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
    void testTheSchemaWasRead() throws MigrationException {
        // guards the two tests above against a regular expression that silently matches nothing
        Map<String, Map<String, Boolean>> schema = schemaOfTheMigrations();
        assertEquals(12, schema.size());
        assertTrue(schema.get("user").get("u_ui_id"));
        assertEquals(Boolean.FALSE, schema.get("post").get("p_published"));
        assertTrue(schema.get("writer_request").get("wr_reason"));
        assertEquals(Boolean.FALSE, schema.get("post_comment").get("pc_approved"));
        assertEquals(Boolean.FALSE, schema.get("post").get("p_lang"));
        assertEquals(Boolean.FALSE, schema.get("http_session").get("hs_id"));
        assertEquals(Boolean.FALSE, schema.get("http_session").get("hs_expiresAt"));
    }

    @Test
    void testColumnChangesOfLaterScriptsAreFollowed() {
        Map<String, Map<String, Boolean>> schema = schema(List.of(
                "CREATE TABLE t (\n    t_id BIGINT NOT NULL PRIMARY KEY,\n    t_a INT NULL,\n    t_b TEXT NOT NULL,\n"
                        + "    t_c VARCHAR(10) NOT NULL,\n    INDEX (t_a)\n) ENGINE = InnoDB;\n"
                        + "CREATE TABLE gone (g_id INT NOT NULL) ENGINE = InnoDB;",
                "-- V003\nALTER TABLE t ADD COLUMN t_d DATETIME NULL, MODIFY t_a INT NOT NULL, DROP COLUMN t_b,\n"
                        + "    ADD INDEX (t_c, t_a), DROP INDEX t_a;\nALTER TABLE t CHANGE t_c t_e VARCHAR(20) NULL;\n"
                        + "ALTER TABLE t RENAME COLUMN t_d TO t_f, ADD CONSTRAINT FOREIGN KEY (t_a) REFERENCES x (x_id);\n"
                        + "DROP TABLE gone;"));
        Map<String, Boolean> expected = new TreeMap<>(Map.of("t_id", false, "t_a", false, "t_e", true, "t_f", true));
        assertEquals(Map.of("t", expected), schema);
    }

}
