package by.bsuir.blog.session;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.security.AccessControl;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.view.Notice;

/**
 * The session attributes the application keeps, and how each is written to {@code http_session.hs_data}:
 * a hand-written, typed text encoding, never Java serialization, so reading a row can only ever build
 * these types. Every attribute has an entry in {@link #CODECS} with its name, its class and how it
 * becomes a list of strings and back:
 * <ul>
 * <li>{@code account}: {@link SessionUser}, as id, login, role and password stamp;</li>
 * <li>{@code csrf}, {@code lang}, {@code target}: strings;</li>
 * <li>{@code notice}: {@link Notice}, as {@code success} or {@code failure}, the key and the
 * arguments.</li>
 * </ul>
 * A session is written like a query string: {@code name=field,field&name=field}, the attributes in
 * the order of their names, every field and then every value percent-encoded (UTF-8), so that
 * {@code &}, {@code =} and {@code ,} only ever separate. For example
 * {@code account=2%2Cwriter%2Cwriter%2Cab12&lang=ru}.
 * <p>
 * <b>A new attribute needs an entry here</b> (and a case in {@code SessionAttributesTest}):
 * {@link #check} refuses to store any other name, or a value of another class, with an
 * {@link IllegalArgumentException}, so the omission shows the first time the code runs. Reading a
 * stored name that has no entry skips it with a warning, because during a deployment an older
 * instance may read a session a newer one wrote. A name in {@link #RETIRED}, one an earlier version
 * kept, is skipped without a warning: sessions written before the deployment still hold it.
 */
public final class SessionAttributes {

    private static final Logger LOGGER = LogManager.getLogger(SessionAttributes.class);

    /** How one attribute's value is written as fields and read back */
    private static final class Codec<T> {
        private final Class<T> type;
        private final Function<T, List<String>> write;
        private final Function<List<String>, T> read;

        Codec(Class<T> type, Function<T, List<String>> write, Function<List<String>, T> read) {
            this.type = type;
            this.write = write;
            this.read = read;
        }

        List<String> write(Object value) {
            return this.write.apply(this.type.cast(value));
        }
    }

    private static final Codec<String> STRING = new Codec<>(String.class, Collections::singletonList,
            fields -> only(fields, 1).get(0));

    private static final Codec<SessionUser> ACCOUNT = new Codec<>(SessionUser.class,
            user -> Arrays.asList(Long.toString(user.getId()), user.getLogin(), user.getRole(),
                    user.getPasswordStamp()),
            fields -> {
                only(fields, 4);
                return new SessionUser(Long.parseLong(fields.get(0)), fields.get(1), fields.get(2), fields.get(3));
            });

    private static final String SUCCESS = "success";
    private static final String FAILURE = "failure";

    private static final Codec<Notice> NOTICE = new Codec<>(Notice.class, notice -> {
        List<String> fields = new ArrayList<>();
        fields.add(notice.isFailure() ? FAILURE : SUCCESS);
        fields.add(notice.getKey());
        fields.addAll(notice.getArgs());
        return fields;
    }, fields -> {
        if (fields.size() < 2 || !(SUCCESS.equals(fields.get(0)) || FAILURE.equals(fields.get(0)))) {
            throw new IllegalArgumentException("not a notice: " + fields.size() + " fields");
        }
        String[] args = fields.subList(2, fields.size()).toArray(new String[0]);
        return FAILURE.equals(fields.get(0)) ? Notice.failure(fields.get(1), args)
                : Notice.success(fields.get(1), args);
    });

    /** Every attribute the application may keep in a session, by name */
    private static final Map<String, Codec<?>> CODECS;

    static {
        Map<String, Codec<?>> codecs = new HashMap<>();
        codecs.put(SessionUser.ATTRIBUTE, ACCOUNT);
        codecs.put(CsrfToken.ATTRIBUTE, STRING);
        codecs.put(SessionUser.LANGUAGE_ATTRIBUTE, STRING);
        codecs.put(AccessControl.TARGET_ATTRIBUTE, STRING);
        codecs.put(Notice.ATTRIBUTE, NOTICE);
        CODECS = Collections.unmodifiableMap(codecs);
    }

    /**
     * Names earlier versions stored and this one no longer keeps: {@code latest}, the last page shown
     * by GET, which {@code LocaleFilter} remembered until phase B of the cloud plan. A stored session
     * may still hold them; reading one drops them quietly, and the next write leaves them out.
     */
    private static final Set<String> RETIRED = Collections.singleton("latest");

    private SessionAttributes() {
    }

    /**
     * Refuses an attribute that cannot be stored: a name without a codec, or a value of another class
     *
     * @throws IllegalArgumentException
     *             naming the attribute
     */
    public static void check(String name, Object value) {
        Codec<?> codec = CODECS.get(name);
        if (codec == null) {
            throw new IllegalArgumentException("Session attribute \"" + name
                    + "\" has no codec: add one to SessionAttributes to keep it in the session");
        }
        if (!codec.type.isInstance(value)) {
            throw new IllegalArgumentException("Session attribute \"" + name + "\" must be a "
                    + codec.type.getName() + ", not " + (value == null ? "null" : value.getClass().getName()));
        }
    }

    /**
     * The attributes as stored
     *
     * @throws IllegalArgumentException
     *             if one of them cannot be stored ({@link #check})
     */
    public static String encode(Map<String, Object> attributes) {
        StringBuilder data = new StringBuilder();
        for (Map.Entry<String, Object> attribute : new TreeMap<>(attributes).entrySet()) {
            check(attribute.getKey(), attribute.getValue());
            StringBuilder fields = new StringBuilder();
            for (String field : CODECS.get(attribute.getKey()).write(attribute.getValue())) {
                if (fields.length() > 0) {
                    fields.append(',');
                }
                fields.append(percentEncode(field));
            }
            if (data.length() > 0) {
                data.append('&');
            }
            data.append(attribute.getKey()).append('=').append(percentEncode(fields.toString()));
        }
        return data.toString();
    }

    /**
     * The attributes of a stored session; a name without a codec is left out, with a warning unless it
     * is a retired one
     *
     * @throws IllegalArgumentException
     *             if the data is malformed or a value is not what its codec writes
     */
    public static Map<String, Object> decode(String data) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        if (data.isEmpty()) {
            return attributes;
        }
        for (String pair : data.split("&", -1)) {
            int equals = pair.indexOf('=');
            if (equals <= 0) {
                throw new IllegalArgumentException("malformed session attribute");
            }
            String name = pair.substring(0, equals);
            Codec<?> codec = CODECS.get(name);
            if (codec == null && RETIRED.contains(name)) {
                LOGGER.debug("Dropped the retired session attribute \"{}\"", name);
                continue;
            }
            if (codec == null) {
                LOGGER.warn("Skipped the session attribute \"{}\", which this version does not know", name);
                continue;
            }
            List<String> fields = new ArrayList<>();
            for (String field : percentDecode(pair.substring(equals + 1)).split(",", -1)) {
                fields.add(percentDecode(field));
            }
            Object value = codec.read.apply(fields);
            if (attributes.put(name, value) != null) {
                throw new IllegalArgumentException("session attribute \"" + name + "\" stored twice");
            }
        }
        return attributes;
    }

    /** The fields if there are exactly {@code count} */
    private static List<String> only(List<String> fields, int count) {
        if (fields.size() != count) {
            throw new IllegalArgumentException("expected " + count + " fields, got " + fields.size());
        }
        return fields;
    }

    private static String percentEncode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    /** @throws IllegalArgumentException for a malformed percent-encoding */
    private static String percentDecode(String text) {
        return URLDecoder.decode(text, StandardCharsets.UTF_8);
    }
}
