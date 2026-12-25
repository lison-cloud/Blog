package by.bsuir.blog.routing;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.dto.Post;

/**
 * The readable addresses of the pages anonymous readers browse, in both directions: from a path to
 * the action and parameters that show it ({@link #resolve}, used by {@code controller.Router}), and
 * from an action and its parameters to the path ({@link #readable}, and the builders such as
 * {@link #post}, which the views call as {@code blog:postPath} and the actions use for their
 * redirects). Every link to a reading page is built here, so the scheme lives in one place:
 *
 * <pre>
 * /                              latestPost   the feed            ?lang=ru&amp;page=n
 * /post/{slug}                   postDetail   postSlug
 * /category/{slug}               relatedPost  category            ?lang=ru&amp;page=n
 * /tag/{title}                   relatedPost  tag (may hold /)    ?lang=ru&amp;page=n
 * /author/{login}                userProfile  userLogin
 * /author/{login}/posts          userPost     userLogin           ?lang=ru&amp;page=n
 * /author/{login}/comments       userComment  userLogin
 * /archive/{yyyy}/{mm}           archive      year, month         ?lang=ru&amp;page=n
 * /tags                          tags
 * /about                         about
 * /search                        search                           ?q=text&amp;lang=ru&amp;page=n
 * /feed.xml                      rss                              ?lang=ru
 * /sitemap.xml                   sitemap
 * /robots.txt                    robots
 * </pre>
 *
 * Paths are relative to the context path and percent-encoded as UTF-8: every character but
 * {@code A-Z a-z 0-9 - . _ ~} is written as {@code %XX}, a space as {@code %20}. A value that cannot
 * be one path segment (empty, {@code .} or {@code ..}, with a {@code /} or a backslash, which Tomcat
 * refuses encoded, or with a control character) keeps the controller's address
 * ({@code /controller?action=...}); a tag's title may hold {@code /}, which separates segments of
 * its path. Forms, the editor, the settings and the admin area keep their {@code /controller}
 * addresses.
 */
public final class Routes {

    /** The front controller's path, which the forms and the other pages keep */
    public static final String CONTROLLER = "/controller";

    /**
     * The prefix of the health checks ({@code controller.HealthServlet}: {@code /health/live} and
     * {@code /health/ready}), which are not pages: no pattern of {@link #URL_PATTERNS} covers them, and
     * robots.txt disallows them
     */
    public static final String HEALTH = "/health/";

    /** The fixed addresses */
    public static final String HOME = "/";
    public static final String TAG_INDEX = "/tags";
    public static final String ABOUT = "/about";
    public static final String SEARCH = "/search";
    public static final String FEED = "/feed.xml";
    public static final String SITEMAP = "/sitemap.xml";
    public static final String ROBOTS = "/robots.txt";

    /**
     * The URL patterns the router servlet is mapped to in {@code web.xml} ({@code ""} is the context
     * root); {@code RoutesTest} checks that the two agree
     */
    public static final List<String> URL_PATTERNS = Collections.unmodifiableList(Arrays.asList("", "/post/*",
            "/category/*", "/tag/*", "/author/*", "/archive/*", TAG_INDEX, ABOUT, SEARCH, FEED, SITEMAP, ROBOTS));

    // the actions of the reading pages, as the views spell them
    static final String LATEST_POST = "latestPost";
    static final String POST_DETAIL = "postDetail";
    static final String RELATED_POST = "relatedPost";
    static final String USER_PROFILE = "userProfile";
    static final String USER_POST = "userPost";
    static final String USER_COMMENT = "userComment";
    static final String ARCHIVE = "archive";
    static final String TAGS = "tags";
    static final String ABOUT_ACTION = "about";
    static final String SEARCH_ACTION = "search";
    static final String RSS = "rss";
    static final String SITEMAP_ACTION = "sitemap";
    static final String ROBOTS_ACTION = "robots";

    /** The request parameter that names the action */
    public static final String ACTION_PARAM = "action";

    private static final String POSTS_TAB = "posts";
    private static final String COMMENTS_TAB = "comments";

    private static final Pattern YEAR = Pattern.compile("[0-9]{4}");
    private static final Pattern MONTH = Pattern.compile("0[1-9]|1[0-2]");

    /**
     * A path and query as a browser sends it, made only of characters that may stand in a path
     * segment or a query: no scheme, host, {@code //}, backslash, space, quote or line break
     */
    private static final Pattern RAW_ADDRESS = Pattern.compile(
            "(/|(?:/[A-Za-z0-9._~%!$'()*+,;=:@-]+)+)(\\?[A-Za-z0-9._~%&=+-]*)?");

    private Routes() {
    }

    /**
     * The page a readable path stands for: its action and the parameters its path carries; empty for
     * a path that is not one of the readable addresses (the router answers 404).
     *
     * @param path
     *            the decoded path inside the application, as the servlet path and the path info
     *            give it ({@code /tag/C++}, not {@code /tag/C%2B%2B})
     */
    public static Optional<Route> resolve(String path) {
        if (path == null || !path.startsWith("/")) {
            return Optional.empty();
        }
        if (HOME.equals(path)) {
            return route(LATEST_POST);
        }
        String[] parts = path.substring(1).split("/", -1);
        for (String part : parts) {
            // an address a browser would have changed ("." and "..") or that the builders never make
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) {
                return Optional.empty();
            }
        }
        switch (parts[0]) {
        case "post":
            return parts.length == 2 ? route(POST_DETAIL, Action.SLUG_PARAM, parts[1]) : Optional.empty();
        case "category":
            return parts.length == 2 ? route(RELATED_POST, Action.CATEGORY_SLUG, parts[1]) : Optional.empty();
        case "tag":
            return parts.length >= 2
                    ? route(RELATED_POST, Action.TAG_TITLE, String.join("/", Arrays.asList(parts).subList(1, parts.length)))
                    : Optional.empty();
        case "author":
            if (parts.length == 2) {
                return route(USER_PROFILE, Action.USER_LOGIN, parts[1]);
            }
            if (parts.length == 3 && POSTS_TAB.equals(parts[2])) {
                return route(USER_POST, Action.USER_LOGIN, parts[1]);
            }
            if (parts.length == 3 && COMMENTS_TAB.equals(parts[2])) {
                return route(USER_COMMENT, Action.USER_LOGIN, parts[1]);
            }
            return Optional.empty();
        case "archive":
            if (parts.length == 3 && YEAR.matcher(parts[1]).matches() && MONTH.matcher(parts[2]).matches()) {
                return route(ARCHIVE, Action.YEAR_PARAM, parts[1], Action.MONTH_PARAM,
                        String.valueOf(Integer.parseInt(parts[2])));
            }
            return Optional.empty();
        default:
            return parts.length == 1 ? fixed("/" + parts[0]) : Optional.empty();
        }
    }

    /** The route of a fixed address */
    private static Optional<Route> fixed(String path) {
        switch (path) {
        case TAG_INDEX:
            return route(TAGS);
        case ABOUT:
            return route(ABOUT_ACTION);
        case SEARCH:
            return route(SEARCH_ACTION);
        case FEED:
            return route(RSS);
        case SITEMAP:
            return route(SITEMAP_ACTION);
        case ROBOTS:
            return route(ROBOTS_ACTION);
        default:
            return Optional.empty();
        }
    }

    private static Optional<Route> route(String action, String... namesAndValues) {
        return Optional.of(new Route(action, map(namesAndValues)));
    }

    /**
     * The readable path, with its query, of the page that these request parameters ask the controller
     * for: {@code action=postDetail&postSlug=hello} gives {@code /post/hello}, and
     * {@code action=search&q=java&page=2} gives {@code /search?q=java&page=2}. Only the parameters the
     * page reads are kept (the search text, the language filter of a list or the RSS feed if it is
     * {@code en} or {@code ru}, and the page number of a list), in that order. Empty if the action is not a
     * reading page, or its parameters cannot be written as a readable path (a missing slug, both a
     * category and a tag, an archive month out of range, a value that cannot be a path segment).
     *
     * @param parameter
     *            the value of a request parameter by name, null if it is missing ({@code request::getParameter})
     */
    public static Optional<String> readable(Function<String, String> parameter) {
        String action = parameter.apply(ACTION_PARAM);
        String page = parameter.apply(Action.PAGE_PARAM);
        String language = parameter.apply(Action.LANGUAGE_FILTER);
        if (!Post.isLanguage(language)) {
            language = null;
        }
        String listQuery = query(Action.LANGUAGE_FILTER, language, Action.PAGE_PARAM, page);
        switch (action == null ? "" : action.toLowerCase(Locale.ROOT)) {
        case "":
        case "latestpost":
            return Optional.of(HOME + listQuery);
        case "postdetail":
            return segment(parameter.apply(Action.SLUG_PARAM)).map(slug -> "/post/" + slug);
        case "relatedpost":
            return listOf(parameter.apply(Action.CATEGORY_SLUG), parameter.apply(Action.TAG_TITLE))
                    .map(path -> path + listQuery);
        case "userprofile":
            return segment(parameter.apply(Action.USER_LOGIN)).map(login -> "/author/" + login);
        case "userpost":
            return segment(parameter.apply(Action.USER_LOGIN))
                    .map(login -> "/author/" + login + "/" + POSTS_TAB + listQuery);
        case "usercomment":
            return segment(parameter.apply(Action.USER_LOGIN)).map(login -> "/author/" + login + "/" + COMMENTS_TAB);
        case "archive":
            return month(parameter.apply(Action.YEAR_PARAM), parameter.apply(Action.MONTH_PARAM))
                    .map(path -> path + listQuery);
        case "tags":
            return Optional.of(TAG_INDEX);
        case "about":
            return Optional.of(ABOUT);
        case "search":
            return Optional.of(SEARCH + query(Action.SEARCH_TEXT, parameter.apply(Action.SEARCH_TEXT),
                    Action.LANGUAGE_FILTER, language, Action.PAGE_PARAM, page));
        case "rss":
            return Optional.of(feed(language));
        case "sitemap":
            return Optional.of(SITEMAP);
        case "robots":
            return Optional.of(ROBOTS);
        default:
            return Optional.empty();
        }
    }

    /** The path of a category's or a tag's list: exactly one of them must be given */
    private static Optional<String> listOf(String category, String tag) {
        boolean hasCategory = category != null && !category.isEmpty();
        boolean hasTag = tag != null && !tag.isEmpty();
        if (hasCategory == hasTag) {
            return Optional.empty();
        }
        return hasCategory ? segment(category).map(slug -> "/category/" + slug) : segments(tag).map(title -> "/tag/" + title);
    }

    /** The path of an archive month, {@code /archive/2022/01}, if the year and month are in range */
    private static Optional<String> month(String year, String month) {
        try {
            int y = Integer.parseInt(year == null ? "" : year.trim());
            int m = Integer.parseInt(month == null ? "" : month.trim());
            if (y < 1000 || y > 9999 || m < 1 || m > 12) {
                return Optional.empty();
            }
            return Optional.of(String.format(Locale.ROOT, "/archive/%04d/%02d", y, m));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    // the builders: the path inside the application of each reading page, readable when the value
    // can be written as one, else the controller's address of the same page

    /** The home page, the feed */
    public static String home() {
        return HOME;
    }

    /** The tag index */
    public static String tagIndex() {
        return TAG_INDEX;
    }

    /** The about page */
    public static String about() {
        return ABOUT;
    }

    /** The search page; its form adds {@code q} */
    public static String search() {
        return SEARCH;
    }

    /** The RSS feed */
    public static String feed() {
        return FEED;
    }

    /**
     * The RSS feed of the posts in this language ({@code /feed.xml?lang=ru}), or of every post for
     * null or a value that is no post's language
     */
    public static String feed(String language) {
        return Post.isLanguage(language) ? FEED + query(Action.LANGUAGE_FILTER, language) : FEED;
    }

    /** The sitemap */
    public static String sitemap() {
        return SITEMAP;
    }

    /** The post with this slug, {@code /post/{slug}} */
    public static String post(String slug) {
        return path(POST_DETAIL, Action.SLUG_PARAM, slug);
    }

    /** The posts in the category with this slug, {@code /category/{slug}} */
    public static String category(String slug) {
        return path(RELATED_POST, Action.CATEGORY_SLUG, slug);
    }

    /** The posts with the tag with this title, {@code /tag/{title}} */
    public static String tag(String title) {
        return path(RELATED_POST, Action.TAG_TITLE, title);
    }

    /** A member's profile, {@code /author/{login}} */
    public static String author(String login) {
        return path(USER_PROFILE, Action.USER_LOGIN, login);
    }

    /** A member's posts, {@code /author/{login}/posts} */
    public static String authorPosts(String login) {
        return path(USER_POST, Action.USER_LOGIN, login);
    }

    /** A member's comments, {@code /author/{login}/comments} */
    public static String authorComments(String login) {
        return path(USER_COMMENT, Action.USER_LOGIN, login);
    }

    /** The archive of a month (1 to 12), {@code /archive/{yyyy}/{mm}} */
    public static String archive(int year, int month) {
        return path(ARCHIVE, Action.YEAR_PARAM, String.valueOf(year), Action.MONTH_PARAM, String.valueOf(month));
    }

    /** The readable path of the action with these parameters, or else its controller address */
    private static String path(String action, String... namesAndValues) {
        Map<String, String> parameters = map(ACTION_PARAM, action);
        parameters.putAll(map(namesAndValues));
        return readable(parameters::get).orElseGet(() -> controller(parameters));
    }

    /** The controller's address of these parameters, each encoded as a form would send it */
    static String controller(Map<String, String> parameters) {
        StringJoiner query = new StringJoiner("&", CONTROLLER + "?", "");
        parameters.forEach((name, value) -> query.add(name + "=" + URLEncoder.encode(value == null ? "" : value,
                StandardCharsets.UTF_8)));
        return query.toString();
    }

    /**
     * Whether an address, as a browser would ask for it (a path inside the application with an
     * optional query, percent-encoded), is one of the readable addresses: a safe page to come back
     * to after logging in or switching the language. It must consist of the characters of a path and
     * a query only, no segment may be empty, {@code .} or {@code ..} (also encoded) or hold an encoded
     * {@code /} or backslash, and its decoded path must {@link #resolve} to a page.
     */
    public static boolean isReadableAddress(String pathAndQuery) {
        if (pathAndQuery == null) {
            return false;
        }
        Matcher address = RAW_ADDRESS.matcher(pathAndQuery);
        if (!address.matches()) {
            return false;
        }
        String rawPath = address.group(1);
        if (HOME.equals(rawPath)) {
            return true;
        }
        StringJoiner decoded = new StringJoiner("/", "/", "");
        for (String raw : rawPath.substring(1).split("/", -1)) {
            Optional<String> segment = decode(raw);
            if (!segment.isPresent() || !isSegment(segment.get())) {
                return false;
            }
            decoded.add(segment.get());
        }
        return resolve(decoded.toString()).isPresent();
    }

    /** The value as one encoded path segment, if it can be one */
    static Optional<String> segment(String value) {
        return value != null && isSegment(value) ? Optional.of(encode(value)) : Optional.empty();
    }

    /** The value as encoded path segments separated by its slashes (a tag's title), if it can be */
    static Optional<String> segments(String value) {
        if (value == null) {
            return Optional.empty();
        }
        StringJoiner path = new StringJoiner("/");
        for (String part : value.split("/", -1)) {
            if (!isSegment(part)) {
                return Optional.empty();
            }
            path.add(encode(part));
        }
        return Optional.of(path.toString());
    }

    /**
     * Whether the decoded value can stand in one path segment: not empty, not {@code .} or {@code ..}
     * (which browsers and Tomcat remove), and without a {@code /} or backslash (which Tomcat refuses
     * encoded) or a control character
     */
    private static boolean isSegment(String value) {
        return !value.isEmpty() && !".".equals(value) && !"..".equals(value)
                && value.chars().noneMatch(c -> c == '/' || c == '\\' || Character.isISOControl(c));
    }

    /** The value percent-encoded as UTF-8, every character but {@code A-Z a-z 0-9 - . _ ~} as %XX */
    static String encode(String value) {
        StringBuilder encoded = new StringBuilder(value.length() + 16);
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '.'
                    || c == '_' || c == '~') {
                encoded.append((char) c);
            } else {
                encoded.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 0xF, 16)));
            }
        }
        return encoded.toString();
    }

    /** The percent-decoded segment (a {@code +} stays a plus), or empty if it is not valid UTF-8 */
    static Optional<String> decode(String raw) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '%') {
                if (i + 2 >= raw.length()) {
                    return Optional.empty();
                }
                int high = Character.digit(raw.charAt(i + 1), 16);
                int low = Character.digit(raw.charAt(i + 2), 16);
                if (high < 0 || low < 0) {
                    return Optional.empty();
                }
                bytes.write(high << 4 | low);
                i += 2;
            } else if (c < 0x80) {
                bytes.write(c);
            } else {
                return Optional.empty();
            }
        }
        try {
            return Optional.of(StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray()))
                    .toString());
        } catch (CharacterCodingException e) {
            return Optional.empty();
        }
    }

    /** The query string of the names and values given, without the empty ones; "" if none is left */
    private static String query(String... namesAndValues) {
        StringJoiner query = new StringJoiner("&", "?", "");
        query.setEmptyValue("");
        for (int i = 0; i < namesAndValues.length; i += 2) {
            String value = namesAndValues[i + 1];
            if (value != null && !value.isEmpty()) {
                query.add(namesAndValues[i] + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8));
            }
        }
        return query.toString();
    }

    private static Map<String, String> map(String... namesAndValues) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            map.put(namesAndValues[i], namesAndValues[i + 1]);
        }
        return map;
    }
}
