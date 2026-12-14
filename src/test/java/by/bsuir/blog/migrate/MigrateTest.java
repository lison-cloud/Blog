package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** The command's exit statuses for what it can tell without a database */
class MigrateTest {

    @Test
    void testWrongArgumentsAreAUsageError() {
        assertEquals(2, Migrate.run(new String[] { "--help" }, Map.of()));
        assertEquals(2, Migrate.run(new String[] { "--promote-admin=" }, Map.of()));
        assertEquals(2, Migrate.run(new String[] { "--promote-admin=a", "--promote-admin=b" }, Map.of()));
    }

    @Test
    void testMissingSettingsFail() {
        assertEquals(1, Migrate.run(new String[0], Map.of()));
        assertEquals(1, Migrate.run(new String[] { "--promote-admin=alice" }, Map.of()));
    }

    @Test
    void testIamWithoutTlsFailsBeforeAnyTokenIsFetched() {
        // the metadata address points nowhere; the refusal comes from the settings
        assertEquals(1, Migrate.run(new String[0], Map.of("BLOG_MIGRATE_URL", "jdbc:mysql://127.0.0.1:1/blog?"
                + "connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8",
                "BLOG_MIGRATE_USERNAME", "blog-migrate", "BLOG_MIGRATE_AUTH", "iam", "BLOG_MIGRATE_METADATA_URL",
                "http://127.0.0.1:1/token")));
    }

}
