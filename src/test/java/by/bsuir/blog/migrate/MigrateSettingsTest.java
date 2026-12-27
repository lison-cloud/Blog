package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MigrateSettingsTest {

    private static final String PARAMETERS = "connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
            + "&characterEncoding=UTF-8";
    private static final String URL = "jdbc:mysql://127.0.0.1:3306/blog?" + PARAMETERS;
    private static final String CLOUD_URL = "jdbc:mysql://blog.example.internal:3306/blog?" + PARAMETERS
            + "&sslMode=VERIFY_IDENTITY";

    private static Map<String, String> local() {
        Map<String, String> environment = new HashMap<>();
        environment.put("BLOG_MIGRATE_URL", URL);
        environment.put("BLOG_MIGRATE_USERNAME", "blog-migrate");
        environment.put("BLOG_MIGRATE_PASSWORD", "secret-password");
        return environment;
    }

    private static Map<String, String> cloud() {
        Map<String, String> environment = new HashMap<>();
        environment.put("BLOG_MIGRATE_URL", CLOUD_URL);
        environment.put("BLOG_MIGRATE_USERNAME", "blog-migrate");
        environment.put("BLOG_MIGRATE_AUTH", "iam");
        return environment;
    }

    private static String refusal(Map<String, String> environment) {
        return assertThrows(MigrationException.class, () -> MigrateSettings.fromEnvironment(environment))
                .getMessage();
    }

    @Test
    void testAPasswordSignIn() throws MigrationException {
        MigrateSettings settings = MigrateSettings.fromEnvironment(local());
        assertEquals(URL, settings.url());
        assertEquals("blog-migrate", settings.username());
        assertEquals("secret-password", settings.password());
        assertEquals(MigrateSettings.Auth.PASSWORD, settings.auth());
        assertEquals(60, settings.lockTimeoutSeconds());
        assertEquals(MetadataServerToken.GOOGLE, settings.metadataUri());
    }

    @Test
    void testAnIamSignInOverTls() throws MigrationException {
        MigrateSettings settings = MigrateSettings.fromEnvironment(cloud());
        assertEquals(MigrateSettings.Auth.IAM, settings.auth());
        assertNull(settings.password());
        assertEquals(URI.create("http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token"),
                settings.metadataUri());
    }

    @Test
    void testIamWithoutTlsIsRefused() {
        Map<String, String> environment = cloud();
        environment.put("BLOG_MIGRATE_URL", URL);
        assertTrue(refusal(environment).contains("must require TLS: sslMode=VERIFY_IDENTITY"));
        for (String mode : new String[] { "DISABLED", "PREFERRED", "" }) {
            environment.put("BLOG_MIGRATE_URL", URL + "&sslMode=" + mode);
            assertTrue(refusal(environment).contains("must require TLS"), mode);
        }
    }

    @Test
    void testEveryTlsModeThatRequiresTlsIsAccepted() throws MigrationException {
        Map<String, String> environment = cloud();
        for (String mode : new String[] { "REQUIRED", "VERIFY_CA", "VERIFY_IDENTITY", "verify_identity" }) {
            environment.put("BLOG_MIGRATE_URL", URL + "&sslmode=" + mode);
            assertEquals(MigrateSettings.Auth.IAM, MigrateSettings.fromEnvironment(environment).auth(), mode);
        }
    }

    @Test
    void testAParameterGivenTwiceIsRefused() {
        Map<String, String> environment = cloud();
        environment.put("BLOG_MIGRATE_URL", CLOUD_URL + "&sslmode=DISABLED");
        assertTrue(refusal(environment).contains("BLOG_MIGRATE_URL names the parameter sslmode twice"));
    }

    @Test
    void testIamWithAPasswordIsRefused() {
        Map<String, String> environment = cloud();
        environment.put("BLOG_MIGRATE_PASSWORD", "x");
        assertTrue(refusal(environment).contains("BLOG_MIGRATE_PASSWORD is set, but BLOG_MIGRATE_AUTH=iam"));
    }

    @Test
    void testIamWithAnEmptyPasswordVariable() throws MigrationException {
        Map<String, String> environment = cloud();
        environment.put("BLOG_MIGRATE_PASSWORD", "");
        assertNull(MigrateSettings.fromEnvironment(environment).password());
    }

    @Test
    void testAnUnknownSignInIsRefused() {
        Map<String, String> environment = local();
        environment.put("BLOG_MIGRATE_AUTH", "kerberos");
        assertTrue(refusal(environment).contains("BLOG_MIGRATE_AUTH must be password or iam"));
    }

    @Test
    void testNothingSetListsEveryProblem() {
        String message = refusal(Map.of());
        assertEquals("the settings are incomplete: BLOG_MIGRATE_URL is not set; BLOG_MIGRATE_USERNAME is not set; "
                + "BLOG_MIGRATE_PASSWORD is not set (or set BLOG_MIGRATE_AUTH=iam)", message);
    }

    @Test
    void testTheUrlNeedsTheApplicationsParameters() {
        Map<String, String> environment = local();
        environment.put("BLOG_MIGRATE_URL", "jdbc:mysql://127.0.0.1:3306/blog?connectionTimeZone=Europe/Warsaw");
        String message = refusal(environment);
        assertTrue(message.contains("must set connectionTimeZone=UTC"), message);
        assertTrue(message.contains("must set forceConnectionTimeZoneToSession=true"), message);
        assertTrue(message.contains("must set characterEncoding=UTF-8"), message);
    }

    @Test
    void testParameterNamesAndValuesIgnoreCase() throws MigrationException {
        Map<String, String> environment = local();
        environment.put("BLOG_MIGRATE_URL", "jdbc:mysql://h/blog?connectiontimezone=utc&FORCECONNECTIONTIMEZONETOSESSION="
                + "TRUE&characterEncoding=utf-8");
        MigrateSettings.fromEnvironment(environment);
    }

    @Test
    void testTheUrlNeedsADatabase() {
        Map<String, String> environment = local();
        environment.put("BLOG_MIGRATE_URL", "jdbc:mysql://127.0.0.1:3306/?" + PARAMETERS);
        assertTrue(refusal(environment).contains("names no database"));
        environment.put("BLOG_MIGRATE_URL", "jdbc:mysql://127.0.0.1:3306?" + PARAMETERS);
        assertTrue(refusal(environment).contains("names no database"));
    }

    @Test
    void testOnlyMysqlUrls() {
        Map<String, String> environment = local();
        environment.put("BLOG_MIGRATE_URL", "jdbc:postgresql://h/blog?" + PARAMETERS);
        assertTrue(refusal(environment).contains("must start with jdbc:mysql://"));
    }

    @Test
    void testTheLockTimeout() throws MigrationException {
        Map<String, String> environment = local();
        environment.put("BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS", "0");
        assertEquals(0, MigrateSettings.fromEnvironment(environment).lockTimeoutSeconds());
        for (String wrong : new String[] { "-1", "3601", "ten" }) {
            environment.put("BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS", wrong);
            assertTrue(refusal(environment).contains("must be a number of seconds from 0 to 3600"), wrong);
        }
    }

    @Test
    void testTheMetadataAddressCanBeAnother() throws MigrationException {
        Map<String, String> environment = cloud();
        environment.put("BLOG_MIGRATE_METADATA_URL", "http://127.0.0.1:8099/token");
        assertEquals(URI.create("http://127.0.0.1:8099/token"), MigrateSettings.fromEnvironment(environment).metadataUri());
        environment.put("BLOG_MIGRATE_METADATA_URL", "file:///etc/passwd");
        assertTrue(refusal(environment).contains("must be an http address"));
    }

    @Test
    void testThePasswordIsNeverShown() throws MigrationException {
        Map<String, String> environment = local();
        environment.put("BLOG_MIGRATE_URL", URL + "&password=in-the-url");
        MigrateSettings settings = MigrateSettings.fromEnvironment(environment);
        assertFalse(settings.toString().contains("secret-password"), settings.toString());
        assertFalse(settings.toString().contains("in-the-url"), settings.toString());
        assertEquals("jdbc:mysql://127.0.0.1:3306/blog", settings.shownUrl());

        environment.put("BLOG_MIGRATE_USERNAME", "");
        assertFalse(refusal(environment).contains("secret-password"));
    }

}
