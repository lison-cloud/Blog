package by.bsuir.blog.jdbc;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The rules every MySQL JDBC URL of the blog must follow, the application's ({@code BLOG_DB_URL},
 * checked by {@code ConnectionPoolFactory}) and the migration runner's ({@code BLOG_MIGRATE_URL},
 * checked by {@code MigrateSettings}), so both read and write the same data the same way:
 * <ul>
 * <li>it starts with {@code jdbc:mysql://} and names a database;</li>
 * <li>it sets {@code connectionTimeZone=UTC} and {@code forceConnectionTimeZoneToSession=true}
 * (the DATETIME columns hold UTC, and {@code NOW()} is UTC too) and {@code characterEncoding=UTF-8}
 * (utf8mb4, whatever the server's default); a URL without them would work, but write dates shifted
 * by the server's or the JVM's time zone;</li>
 * <li>it names no parameter twice, so this check and the driver cannot read different values.</li>
 * </ul>
 * Parameter names are compared without case, as Connector/J reads them, and so are the required
 * values. The problems name parameters only, never a value, so a password given in the URL is never
 * shown. Plain Java with no dependency: the runner has no servlet API and no pool.
 */
public final class MysqlUrl {

    public static final String PREFIX = "jdbc:mysql://";

    /** The parameters every URL needs, and their values (compared without case) */
    public static final Map<String, String> REQUIRED_PARAMETERS = requiredParameters();

    private MysqlUrl() {
    }

    private static Map<String, String> requiredParameters() {
        Map<String, String> required = new LinkedHashMap<>();
        required.put("connectionTimeZone", "UTC");
        required.put("forceConnectionTimeZoneToSession", "true");
        required.put("characterEncoding", "UTF-8");
        return Collections.unmodifiableMap(required);
    }

    /**
     * What is wrong with the URL, each problem a sentence that starts with {@code name}
     *
     * @param url  the URL, not null
     * @param name how the problems call it, e.g. {@code BLOG_DB_URL}
     * @return the problems, empty when the URL follows every rule
     */
    public static List<String> problems(String url, String name) {
        List<String> problems = new ArrayList<>();
        if (!url.startsWith(PREFIX)) {
            problems.add(name + " must start with " + PREFIX);
            return problems;
        }
        if (database(url).isEmpty()) {
            problems.add(name + " names no database (jdbc:mysql://host:port/blog?...)");
        }
        Map<String, String> parameters = new LinkedHashMap<>();
        String twice;
        try {
            twice = read(url, parameters);
        } catch (IllegalArgumentException e) {
            problems.add(name + " has a parameter that is not correctly percent-encoded");
            return problems;
        }
        if (twice != null) {
            problems.add(name + " names the parameter " + twice + " twice");
        }
        for (Map.Entry<String, String> required : REQUIRED_PARAMETERS.entrySet()) {
            String given = parameters.get(required.getKey().toLowerCase(Locale.ROOT));
            if (given == null || !given.equalsIgnoreCase(required.getValue())) {
                problems.add(name + " must set " + required.getKey() + "=" + required.getValue());
            }
        }
        return problems;
    }

    /**
     * The URL's parameters, decoded, with names in lower case; when a name is given twice, the last
     * value; empty when one is not correctly percent-encoded (check {@link #problems} first)
     */
    public static Map<String, String> parameters(String url) {
        Map<String, String> parameters = new LinkedHashMap<>();
        try {
            read(url, parameters);
        } catch (IllegalArgumentException e) {
            return new LinkedHashMap<>();
        }
        return parameters;
    }

    /**
     * Fills {@code parameters} and returns the name of a parameter given twice, as written, or null
     *
     * @throws IllegalArgumentException for a malformed percent-encoding
     */
    private static String read(String url, Map<String, String> parameters) {
        String twice = null;
        int query = url.indexOf('?');
        if (query < 0) {
            return null;
        }
        for (String pair : url.substring(query + 1).split("&")) {
            int equals = pair.indexOf('=');
            String name = equals < 0 ? pair : pair.substring(0, equals);
            String value = equals < 0 ? "" : pair.substring(equals + 1);
            String key = URLDecoder.decode(name, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (parameters.containsKey(key) && twice == null) {
                twice = name;
            }
            parameters.put(key, URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return twice;
    }

    /** The database part of jdbc:mysql://host:port/database?..., empty when there is none */
    private static String database(String url) {
        String rest = url.substring(PREFIX.length());
        int query = rest.indexOf('?');
        if (query >= 0) {
            rest = rest.substring(0, query);
        }
        int slash = rest.indexOf('/');
        return slash < 0 ? "" : rest.substring(slash + 1);
    }

    /** The URL without its parameters, which may hold secrets, for a log */
    public static String withoutParameters(String url) {
        int query = url.indexOf('?');
        return query < 0 ? url : url.substring(0, query);
    }

}
