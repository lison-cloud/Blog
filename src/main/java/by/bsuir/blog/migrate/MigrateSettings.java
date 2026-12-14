package by.bsuir.blog.migrate;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The runner's settings, from environment variables only (never from a file in the WAR, which
 * holds the application's development defaults):
 * <dl>
 * <dt>{@code BLOG_MIGRATE_URL}</dt>
 * <dd>the JDBC URL with the database, e.g.
 * {@code jdbc:mysql://127.0.0.1:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8};
 * the three parameters are required, as for the application, so the scripts' text and their
 * dates mean the same as the application's</dd>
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

    /** URL parameters every run needs, and their values (compared without case) */
    private static final Map<String, String> REQUIRED_PARAMETERS = requiredParameters();
    /** The key under which {@link #parameters} reports a parameter given twice */
    private static final String TWICE = " twice";
    private static final Set<String> TLS_MODES = Set.of("REQUIRED", "VERIFY_CA", "VERIFY_IDENTITY");

    private static Map<String, String> requiredParameters() {
        Map<String, String> required = new LinkedHashMap<>();
        required.put("connectionTimeZone", "UTC");
        required.put("forceConnectionTimeZoneToSession", "true");
        required.put("characterEncoding", "UTF-8");
        return required;
    }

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
        } else if (!url.startsWith("jdbc:mysql://")) {
            problems.add(URL + " must start with jdbc:mysql://");
        } else {
            if (database(url).isEmpty()) {
                problems.add(URL + " names no database (jdbc:mysql://host:port/blog?...)");
            }
            parameters = parameters(url);
            if (parameters.containsKey(TWICE)) {
                problems.add(URL + " names the parameter " + parameters.get(TWICE) + " twice");
            }
            for (Map.Entry<String, String> required : REQUIRED_PARAMETERS.entrySet()) {
                String given = parameters.get(required.getKey().toLowerCase(Locale.ROOT));
                if (given == null || !given.equalsIgnoreCase(required.getValue())) {
                    problems.add(URL + " must set " + required.getKey() + "=" + required.getValue());
                }
            }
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
        int query = this.url.indexOf('?');
        return query < 0 ? this.url : this.url.substring(0, query);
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

    /** The database part of jdbc:mysql://host:port/database?..., empty when there is none */
    private static String database(String url) {
        String rest = url.substring("jdbc:mysql://".length());
        int query = rest.indexOf('?');
        if (query >= 0) {
            rest = rest.substring(0, query);
        }
        int slash = rest.indexOf('/');
        return slash < 0 ? "" : rest.substring(slash + 1);
    }

    /**
     * The URL's parameters, names in lower case (Connector/J reads them without case); a name given
     * twice is reported under {@link #TWICE}, so this check and the driver cannot read different
     * values
     */
    private static Map<String, String> parameters(String url) {
        Map<String, String> parameters = new LinkedHashMap<>();
        int query = url.indexOf('?');
        if (query < 0) {
            return parameters;
        }
        for (String pair : url.substring(query + 1).split("&")) {
            int equals = pair.indexOf('=');
            String name = equals < 0 ? pair : pair.substring(0, equals);
            String value = equals < 0 ? "" : pair.substring(equals + 1);
            String key = URLDecoder.decode(name, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (parameters.containsKey(key)) {
                parameters.put(TWICE, name);
            }
            parameters.put(key, URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return parameters;
    }

}
