package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.repository.IntegrationDatabase;

/**
 * The migration runner on MySQL, as the account {@code blog-migrate} with the rights the cloud's
 * IAM account gets: an empty database, a second run, a new script, two runs at once, a failed
 * script, a changed script, the first admin, and the command with its environment.
 */
class MigratorIT {

    private List<MigrationScript> released;

    @BeforeEach
    void emptyDatabase() throws IOException, SQLException, MigrationException {
        IntegrationDatabase.empty();
        this.released = MigrationScripts.load();
    }

    private List<MigrationScript> with(MigrationScript... more) {
        List<MigrationScript> scripts = new ArrayList<>(this.released);
        scripts.addAll(List.of(more));
        return scripts;
    }

    private static List<String> names(List<MigrationScript> scripts) {
        return scripts.stream().map(MigrationScript::fileName).toList();
    }

    private static long count(String sql, Object... values) throws SQLException {
        try (Connection root = IntegrationDatabase.root(); PreparedStatement ps = root.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static void root(String sql) throws SQLException {
        try (Connection root = IntegrationDatabase.root(); Statement st = root.createStatement()) {
            st.execute(sql);
        }
    }

    private static long tables() throws SQLException {
        return count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'blog'");
    }

    /** sv_version to "sv_checksum sv_success" */
    private static Map<Integer, String> schemaVersion() throws SQLException {
        Map<Integer, String> rows = new HashMap<>();
        try (Connection root = IntegrationDatabase.root(); Statement st = root.createStatement();
                ResultSet rs = st.executeQuery("SELECT sv_version, sv_checksum, sv_success FROM blog.schema_version")) {
            while (rs.next()) {
                rows.put(rs.getInt(1), rs.getString(2) + " " + rs.getBoolean(3));
            }
        }
        return rows;
    }

    @Test
    void testAnEmptyDatabaseGetsTheCurrentSchema() throws Exception {
        assertEquals(0, tables());

        List<MigrationScript> applied = IntegrationDatabase.migrator(this.released, 5).migrate();

        assertEquals(List.of("V001__schema.sql", "V002__grants.sql"), names(applied));
        // the 12 tables of V001 and schema_version
        assertEquals(13, tables());
        assertEquals(Map.of(1, this.released.get(0).checksum() + " true", 2, this.released.get(1).checksum() + " true"),
                schemaVersion());
        assertEquals(1, count("SELECT COUNT(*) FROM blog.schema_version WHERE sv_version = 1 AND sv_description = "
                + "'schema' AND sv_script = 'V001__schema.sql' AND sv_appliedAt > UTC_TIMESTAMP() - INTERVAL 1 MINUTE"));
        assertEquals(3, count("SELECT COUNT(*) FROM blog.user_role"));
        // V002 gave the application's account its four rights
        try (Connection root = IntegrationDatabase.root(); Statement st = root.createStatement();
                ResultSet rs = st.executeQuery("SHOW GRANTS FOR 'blog'@'%'")) {
            List<String> grants = new ArrayList<>();
            while (rs.next()) {
                grants.add(rs.getString(1));
            }
            assertTrue(grants.contains("GRANT SELECT, INSERT, UPDATE, DELETE ON `blog`.* TO `blog`@`%`"),
                    grants.toString());
        }
    }

    @Test
    void testASecondRunAppliesNothing() throws Exception {
        IntegrationDatabase.migrator(this.released, 5).migrate();
        Map<Integer, String> before = schemaVersion();
        long appliedAt = count("SELECT UNIX_TIMESTAMP(MAX(sv_appliedAt)) FROM blog.schema_version");

        assertEquals(List.of(), IntegrationDatabase.migrator(this.released, 5).migrate());

        assertEquals(before, schemaVersion());
        assertEquals(appliedAt, count("SELECT UNIX_TIMESTAMP(MAX(sv_appliedAt)) FROM blog.schema_version"));
    }

    @Test
    void testANewScriptIsAppliedOnce() throws Exception {
        IntegrationDatabase.migrator(this.released, 5).migrate();
        MigrationScript next = MigrationScript.of("V003__probe.sql", "-- a test script; with a semicolon\n"
                + "CREATE TABLE probe (\n    pr_id INT NOT NULL PRIMARY KEY,\n    pr_text VARCHAR(100) NOT NULL\n"
                + ") ENGINE = InnoDB;\n"
                + "INSERT INTO probe VALUES (1, 'it''s; \\\\ \"fine\" `here` -- not a comment /* nor this */ привет');\n"
                + "ALTER TABLE post ADD COLUMN p_probe INT NULL;");

        assertEquals(List.of("V003__probe.sql"), names(IntegrationDatabase.migrator(with(next), 5).migrate()));
        assertEquals(List.of(), IntegrationDatabase.migrator(with(next), 5).migrate());

        assertEquals(1, count("SELECT COUNT(*) FROM blog.probe WHERE pr_text = ?",
                "it's; \\ \"fine\" `here` -- not a comment /* nor this */ привет"));
        assertEquals(1, count("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = 'blog' "
                + "AND table_name = 'post' AND column_name = 'p_probe'"));
        assertEquals(next.checksum() + " true", schemaVersion().get(3));
    }

    @Test
    void testTwoRunsAtOnceAreSerializedByTheLock() throws Exception {
        // the third script takes a second, so the second run has to wait for the lock
        MigrationScript slow = MigrationScript.of("V003__slow.sql", "DO SLEEP(1);\nCREATE TABLE slow (s INT NULL);");
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            List<Future<List<MigrationScript>>> runs = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                runs.add(threads.submit(() -> {
                    start.await();
                    return IntegrationDatabase.migrator(with(slow), 30).migrate();
                }));
            }
            List<Integer> applied = new ArrayList<>();
            for (Future<List<MigrationScript>> run : runs) {
                applied.add(run.get(60, TimeUnit.SECONDS).size());
            }
            applied.sort(null);
            // one run applied all three, the other found nothing to do
            assertEquals(List.of(0, 3), applied);
        } finally {
            threads.shutdownNow();
        }
        assertEquals(3, schemaVersion().size());
    }

    @Test
    void testARunGivesUpWhenAnotherHoldsTheLock() throws Exception {
        try (Connection other = IntegrationDatabase.root(); Statement st = other.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT GET_LOCK('blog-migrate', 0)")) {
                rs.next();
                assertEquals(1, rs.getInt(1));
            }
            MigrationException e = assertThrows(MigrationException.class,
                    () -> IntegrationDatabase.migrator(this.released, 1).migrate());
            assertTrue(e.getMessage().startsWith("another migration run has held the lock blog-migrate for 1 s"),
                    e.getMessage());
            // it stopped before it touched anything
            assertEquals(0, tables());
        }
        // the other connection has closed, and its lock is free
        assertEquals(2, IntegrationDatabase.migrator(this.released, 1).migrate().size());
    }

    @Test
    void testAFailedScriptIsRecordedAndBlocksTheNextRun() throws Exception {
        IntegrationDatabase.migrator(this.released, 5).migrate();
        MigrationScript broken = MigrationScript.of("V003__broken.sql",
                "CREATE TABLE half (h INT NULL);\nINSERT INTO nowhere VALUES (1);\nCREATE TABLE never (n INT NULL);");

        MigrationException failed = assertThrows(MigrationException.class,
                () -> IntegrationDatabase.migrator(with(broken), 5).migrate());

        assertTrue(failed.getMessage().startsWith("V003__broken.sql failed at statement 2 of 3 (INSERT INTO nowhere "
                + "VALUES (1)): Table 'blog.nowhere' doesn't exist"), failed.getMessage());
        assertEquals(broken.checksum() + " false", schemaVersion().get(3));
        // DDL is committed statement by statement: the first statement stays, the third never ran
        assertEquals(1, count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'blog' "
                + "AND table_name = 'half'"));
        assertEquals(0, count("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'blog' "
                + "AND table_name = 'never'"));

        // the fixed script is refused until a person has cleared the failure
        MigrationScript fixed = MigrationScript.of("V003__broken.sql",
                "CREATE TABLE half (h INT NULL);\nCREATE TABLE never (n INT NULL);");
        MigrationException refused = assertThrows(MigrationException.class,
                () -> IntegrationDatabase.migrator(with(fixed), 5).migrate());
        assertTrue(refused.getMessage().startsWith("V003__broken.sql failed or was interrupted"), refused.getMessage());

        // the recovery the message describes
        root("DROP TABLE blog.half");
        root("DELETE FROM blog.schema_version WHERE sv_version = 3");
        assertEquals(List.of("V003__broken.sql"), names(IntegrationDatabase.migrator(with(fixed), 5).migrate()));
        assertEquals(fixed.checksum() + " true", schemaVersion().get(3));
    }

    @Test
    void testAScriptThatCannotBeSplitIsRefusedBeforeAnythingRuns() throws Exception {
        IntegrationDatabase.migrator(this.released, 5).migrate();
        MigrationScript unterminated = MigrationScript.of("V003__unterminated.sql",
                "CREATE TABLE never (n INT NULL);\nINSERT INTO never VALUES ('open;");
        MigrationException e = assertThrows(MigrationException.class,
                () -> IntegrationDatabase.migrator(with(unterminated), 5).migrate());
        assertEquals("V003__unterminated.sql: unterminated string at line 2", e.getMessage());
        assertFalse(schemaVersion().containsKey(3));
        assertEquals(13, tables());
    }

    @Test
    void testAChangedScriptIsRefused() throws Exception {
        MigrationScript three = MigrationScript.of("V003__three.sql", "CREATE TABLE three (t INT NULL);");
        IntegrationDatabase.migrator(with(three), 5).migrate();
        MigrationScript edited = MigrationScript.of("V003__three.sql", "CREATE TABLE three (t BIGINT NULL);");
        MigrationScript four = MigrationScript.of("V004__four.sql", "CREATE TABLE four (f INT NULL);");

        MigrationException e = assertThrows(MigrationException.class,
                () -> IntegrationDatabase.migrator(with(edited, four), 5).migrate());

        assertTrue(e.getMessage().startsWith("V003__three.sql has changed since it was applied"), e.getMessage());
        // V004 did not run either
        assertEquals(3, schemaVersion().size());
    }

    @Test
    void testTheFirstAdminIsPromoted() throws Exception {
        IntegrationDatabase.fresh().close();
        Migrator migrator = IntegrationDatabase.migrator(this.released, 5);

        assertTrue(migrator.promoteAdmin("andrey2008"));
        assertFalse(migrator.promoteAdmin("Andrey2008"));
        MigrationException e = assertThrows(MigrationException.class, () -> migrator.promoteAdmin("nobody"));

        assertEquals("no member has the login nobody: sign up first", e.getMessage());
        assertEquals(1, count("SELECT COUNT(*) FROM blog.user WHERE u_login = 'Andrey2008' AND u_ur_id = 1"));
        // nobody else changed: the seed's admin and four writers
        assertEquals(2, count("SELECT COUNT(*) FROM blog.user WHERE u_ur_id = 1"));
        assertEquals(4, count("SELECT COUNT(*) FROM blog.user WHERE u_ur_id = 2"));
    }

    @Test
    void testTheCommandWithItsEnvironment() throws Exception {
        Map<String, String> environment = Map.of("BLOG_MIGRATE_URL", IntegrationDatabase.jdbcUrl("blog"),
                "BLOG_MIGRATE_USERNAME", "blog-migrate", "BLOG_MIGRATE_PASSWORD", "blog-migrate-dev",
                "BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS", "5");

        assertEquals(0, Migrate.run(new String[0], environment));
        assertEquals(13, tables());
        assertEquals(0, Migrate.run(new String[0], environment));
        // no member yet
        assertEquals(1, Migrate.run(new String[] { "--promote-admin=admin" }, environment));

        Map<String, String> wrongPassword = new HashMap<>(environment);
        wrongPassword.put("BLOG_MIGRATE_PASSWORD", "wrong");
        assertEquals(1, Migrate.run(new String[0], wrongPassword));
    }

}
