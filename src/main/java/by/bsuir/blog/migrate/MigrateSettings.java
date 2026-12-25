package by.bsuir.blog.migrate;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import by.bsuir.blog.jdbc.MysqlUrl;

/**
 * The runner's settings, from environment variables only (never from a file in the WAR, which
 * holds the application's development defaults):
 * <dl>
 * <dt>{@code BLOG_MIGRATE_URL}</dt>
 * <dd>the JDBC URL with the database, e.g.
 * {@code jdbc:mysql://127.0.0.1:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8};
 * the three parameters are required, as for the application ({@link MysqlUrl}, the one check for
 * both), so the scripts' text and their dates mean the same as the application's</dd>
 * <dt>{@code BLOG_MIGRATE_USERNAME}</dt>
 * <dd>the account, with every privilege on the schema and the GRANT OPTION</dd>
 * <dt>{@code BLOG_MIGRATE_AUTH}</dt>
 * <dd>{@code password} (the default) or {@code iam}</dd>
 * <dt>{@code BLOG_MIGRATE_PASSWORD}</dt>
 * <dd>its password, with {@code password}; not set with {@code iam}</dd>
 * <dt>{@code BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS}</dt>
 * <dd>how long to wait for another run, 0 to 3600, default 60</dd>
 * <dt>{@code BLOG_MIGRATE_METADATA_URL}</dt>
 * <dd>with {@code iam}, where the token comes from; default {@link MetadataServerToken#GOOGLE}, other
 * values are for tests</dd>
 * </dl>
 * With {@code iam} the password is a token sent in clear text: MySQL's IAM sign-in uses the client
 * plugin {@code mysql_clear_password}, which Connector/J has enabled by default and uses only over
 * TLS. The URL must therefore require TLS ({@code sslMode=REQUIRED}, {@code VERIFY_CA} or
 * {@code VERIFY_IDENTITY}, the last in Google Cloud), so a missing TLS setting is an error here and
 * not a refusal deep in the driver.
 *
 * @param url                the JDBC URL
 * @param username           the account
 * @param password           its password; null with IAM
 * @param auth               how it signs in
 * @param lockTimeoutSeconds how long to wait for another run
 * @param metadataUri        the token's address, with IAM
 */
public record MigrateSettings(String url, String username, String password, Auth auth, int lockTimeoutSeconds,
        URI metadataUri) {

    /** How the runner signs in */
    public enum Auth {
        /** with {@code BLOG_MIGRATE_PASSWORD} */
        PASSWORD,
        /** with a token of the metadata server, as the password, over TLS */
        IAM
    }

    public static final String URL = "BLOG_MIGRATE_URL";
    public static final String USERNAME = "BLOG_MIGRATE_USERNAME";
    public static final String PASSWORD = "BLOG_MIGRATE_PASSWORD";
    public static final String AUTH = "BLOG_MIGRATE_AUTH";
    public static final String LOCK_TIMEOUT = "BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS";
    public static final String METADATA_URL = "BLOG_MIGRATE_METADATA_URL";

    private static final int DEFAULT_LOCK_TIMEOUT = 60;
    private static final int MAX_LOCK_TIMEOUT = 3600;

    private static final Set<String> TLS_MODES = Set.of("REQUIRED", "VERIFY_CA", "VERIFY_IDENTITY");

    /**
     * Reads and checks the settings
     *
     * @param environment {@code System.getenv()}, or a test's map
     * @throws MigrationException listing every problem, without the password
     */
    public static MigrateSettings fromEnvironment(Map<String, String> environment) throws MigrationException {
        List<String> problems = new ArrayList<>();

        String url = value(environment, URL);
        Map<String, String> parameters = Map.of();
        if (url == null) {
            problems.add(URL + " is not set");
        } else {
            problems.addAll(MysqlUrl.problems(url, URL));
            parameters = MysqlUrl.parameters(url);
        }

        String username = value(environment, USERNAME);
        if (username == null) {
            problems.add(USERNAME + " is not set");
        }

        Auth auth = Auth.PASSWORD;
        String authName = value(environment, AUTH);
        if (authName != null) {
            try {
                auth = Auth.valueOf(authName.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                problems.add(AUTH + " must be password or iam");
            }
        }

        String password = environment.get(PASSWORD);
        if (auth == Auth.PASSWORD && password == null) {
            problems.add(PASSWORD + " is not set (or set " + AUTH + "=iam)");
        }
        if (auth == Auth.IAM) {
            if (password != null && !password.isEmpty()) {
                problems.add(PASSWORD + " is set, but " + AUTH + "=iam signs in with a token");
            }
            String sslMode = parameters.get("sslmode");
            if (url != null && (sslMode == null || !TLS_MODES.contains(sslMode.toUpperCase(Locale.ROOT)))) {
                problems.add(AUTH + "=iam sends the token in clear text (mysql_clear_password), so " + URL
                        + " must require TLS: sslMode=VERIFY_IDENTITY (or REQUIRED, VERIFY_CA)");
            }
        }

        int lockTimeout = DEFAULT_LOCK_TIMEOUT;
        String lockTimeoutValue = value(environment, LOCK_TIMEOUT);
        if (lockTimeoutValue != null) {
            try {
                lockTimeout = Integer.parseInt(lockTimeoutValue);
            } catch (NumberFormatException e) {
                lockTimeout = -1;
            }
            if (lockTimeout < 0 || lockTimeout > MAX_LOCK_TIMEOUT) {
                problems.add(LOCK_TIMEOUT + " must be a number of seconds from 0 to " + MAX_LOCK_TIMEOUT);
            }
        }

        URI metadata = MetadataServerToken.GOOGLE;
        String metadataValue = value(environment, METADATA_URL);
        if (metadataValue != null) {
            try {
                metadata = URI.create(metadataValue);
                if (!"http".equals(metadata.getScheme()) && !"https".equals(metadata.getScheme())) {
                    problems.add(METADATA_URL + " must be an http address");
                }
            } catch (IllegalArgumentException e) {
                problems.add(METADATA_URL + " is not an address");
            }
        }

        if (!problems.isEmpty()) {
            throw new MigrationException("the settings are incomplete: " + String.join("; ", problems));
        }
        return new MigrateSettings(url, username, auth == Auth.IAM ? null : password, auth, lockTimeout, metadata);
    }

    /** The URL without its parameters, which may hold secrets, for the log */
    public String shownUrl() {
        return MysqlUrl.withoutParameters(this.url);
    }

    @Override
    public String toString() {
        // never the password
        return "MigrateSettings[" + shownUrl() + " as " + this.username + ", " + this.auth + "]";
    }

    private static String value(Map<String, String> environment, String name) {
        String value = environment.get(name);
        return value == null || value.isBlank() ? null : value.strip();
    }

}
