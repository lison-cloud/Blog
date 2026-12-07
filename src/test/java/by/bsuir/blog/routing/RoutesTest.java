package by.bsuir.blog.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;

import org.junit.jupiter.api.Test;

class RoutesTest {

    private static Map<String, String> params(String... namesAndValues) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            map.put(namesAndValues[i], namesAndValues[i + 1]);
        }
        return map;
    }

    private static void assertRoute(String path, String action, String... namesAndValues) {
        Optional<Route> route = Routes.resolve(path);
        assertTrue(route.isPresent(), path);
        assertEquals(action, route.get().getAction(), path);
        assertEquals(params(namesAndValues), route.get().getParameters(), path);
    }

    /** What a servlet container does with the path before the router sees it: each segment decoded */
    private static String decoded(String rawPath) {
        String path = rawPath.contains("?") ? rawPath.substring(0, rawPath.indexOf('?')) : rawPath;
        if ("/".equals(path)) {
            return path;
        }
        StringJoiner joined = new StringJoiner("/", "/", "");
        for (String segment : path.substring(1).split("/", -1)) {
            joined.add(Routes.decode(segment).get());
        }
        return joined.toString();
    }

    private static Optional<String> readable(String... namesAndValues) {
        return Routes.readable(params(namesAndValues)::get);
    }

    @Test
    void testEveryReadablePathResolvesToItsActionAndParameters() {
        assertRoute("/", "latestPost");
        assertRoute("/post/597959", "postDetail", "postSlug", "597959");
        assertRoute("/category/develop", "relatedPost", "category", "develop");
        assertRoute("/tag/Java", "relatedPost", "tag", "Java");
        assertRoute("/author/writer", "userProfile", "userLogin", "writer");
        assertRoute("/author/writer/posts", "userPost", "userLogin", "writer");
        assertRoute("/author/writer/comments", "userComment", "userLogin", "writer");
        assertRoute("/archive/2022/01", "archive", "year", "2022", "month", "1");
        assertRoute("/archive/2021/12", "archive", "year", "2021", "month", "12");
        assertRoute("/tags", "tags");
        assertRoute("/about", "about");
        assertRoute("/search", "search");
        assertRoute("/feed.xml", "rss");
        assertRoute("/sitemap.xml", "sitemap");
        assertRoute("/robots.txt", "robots");
    }

    @Test
    void testDecodedValuesAreTakenAsTheyAre() {
        // the container has decoded the path: Cyrillic, %, spaces, + and other characters arrive as text
        assertRoute("/post/привет-мир", "postDetail", "postSlug", "привет-мир");
        assertRoute("/tag/Big Data", "relatedPost", "tag", "Big Data");
        assertRoute("/tag/C++", "relatedPost", "tag", "C++");
        assertRoute("/tag/100%", "relatedPost", "tag", "100%");
        assertRoute("/tag/.NET", "relatedPost", "tag", ".NET");
        assertRoute("/author/Андрей", "userProfile", "userLogin", "Андрей");
        // a tag's title may hold slashes: the rest of the path is the title
        assertRoute("/tag/CI/CD", "relatedPost", "tag", "CI/CD");
        assertRoute("/tag/a/b/c", "relatedPost", "tag", "a/b/c");
    }

    @Test
    void testUnknownAndMalformedPathsResolveToNothing() {
        for (String path : Arrays.asList(null, "", "post", "/post", "/post/", "/post/a/b", "/post//a", "/category",
                "/category/a/b", "/tag", "/tag/", "/tag/a/", "/tag//a", "/tag/a//b", "/tag/./a", "/tag/a/..",
                "/author", "/author/a/b", "/author/a/posts/x", "/author/a/Posts", "/archive", "/archive/2022",
                "/archive/2022/1", "/archive/2022/13", "/archive/2022/00", "/archive/22/01", "/archive/2022/01/02",
                "/archive/year/01", "/tags/", "/tags/x", "/about/x", "/feed", "/rss", "/controller", "/unknown",
                "/post/..", "/post/.")) {
            assertFalse(Routes.resolve(path).isPresent(), String.valueOf(path));
        }
    }

    @Test
    void testParametersGiveTheReadablePath() {
        assertEquals(Optional.of("/"), readable());
        assertEquals(Optional.of("/"), readable("action", "latestPost"));
        assertEquals(Optional.of("/?page=2"), readable("action", "LATESTPOST", "page", "2"));
        assertEquals(Optional.of("/post/597959"), readable("action", "postDetail", "postSlug", "597959", "page", "2"));
        assertEquals(Optional.of("/category/develop?page=3"),
                readable("action", "relatedPost", "category", "develop", "page", "3"));
        assertEquals(Optional.of("/tag/Big%20Data"), readable("action", "relatedPost", "tag", "Big Data"));
        assertEquals(Optional.of("/author/writer"), readable("action", "userProfile", "userLogin", "writer"));
        assertEquals(Optional.of("/author/writer/posts?page=2"),
                readable("action", "userPost", "userLogin", "writer", "page", "2"));
        assertEquals(Optional.of("/author/writer/comments"), readable("action", "userComment", "userLogin", "writer"));
        assertEquals(Optional.of("/archive/2022/01"), readable("action", "archive", "year", "2022", "month", "1"));
        assertEquals(Optional.of("/archive/2021/12?page=2"),
                readable("action", "archive", "year", "2021", "month", "12", "page", "2"));
        assertEquals(Optional.of("/tags"), readable("action", "tags"));
        assertEquals(Optional.of("/about"), readable("action", "about"));
        assertEquals(Optional.of("/search?q=big+data&page=2"),
                readable("action", "search", "q", "big data", "page", "2"));
        assertEquals(Optional.of("/search"), readable("action", "search"));
        assertEquals(Optional.of("/feed.xml"), readable("action", "rss"));
        assertEquals(Optional.of("/sitemap.xml"), readable("action", "sitemap"));
        assertEquals(Optional.of("/robots.txt"), readable("action", "robots"));
        // parameters the page does not read are left out
        assertEquals(Optional.of("/about"), readable("action", "about", "utm_source", "x", "page", "2"));
    }

    @Test
    void testTheLanguageFilterIsKeptOnTheListsAndTheFeedOnly() {
        assertEquals(Optional.of("/?lang=ru&page=2"), readable("action", "latestPost", "page", "2", "lang", "ru"));
        assertEquals(Optional.of("/category/develop?lang=en"), readable("action", "relatedPost", "category", "develop", "lang", "en"));
        assertEquals(Optional.of("/tag/Java?lang=ru"), readable("action", "relatedPost", "tag", "Java", "lang", "ru"));
        assertEquals(Optional.of("/author/writer/posts?lang=ru"), readable("action", "userPost", "userLogin", "writer", "lang", "ru"));
        assertEquals(Optional.of("/archive/2021/12?lang=en&page=2"),
                readable("action", "archive", "year", "2021", "month", "12", "page", "2", "lang", "en"));
        assertEquals(Optional.of("/search?q=pool&lang=ru&page=2"), readable("action", "search", "q", "pool", "page", "2", "lang", "ru"));
        assertEquals(Optional.of("/feed.xml?lang=ru"), readable("action", "rss", "lang", "ru"));
        // the pages that are no list ignore it
        assertEquals(Optional.of("/post/597959"), readable("action", "postDetail", "postSlug", "597959", "lang", "ru"));
        assertEquals(Optional.of("/tags"), readable("action", "tags", "lang", "ru"));
        assertEquals(Optional.of("/author/writer"), readable("action", "userProfile", "userLogin", "writer", "lang", "ru"));
        // only a post's language: anything else is every language
        assertEquals(Optional.of("/"), readable("action", "latestPost", "lang", "de"));
        assertEquals(Optional.of("/feed.xml"), readable("action", "rss", "lang", "<x>"));
        assertEquals("/feed.xml?lang=en", Routes.feed("en"));
        assertEquals("/feed.xml", Routes.feed(null));
        assertEquals("/feed.xml", Routes.feed("RU"));
        // a filtered list is a page to come back to after logging in or switching the language
        assertTrue(Routes.isReadableAddress("/category/develop?lang=ru&page=2"));
    }

    @Test
    void testParametersThatCannotBeAReadablePathGiveNothing() {
        assertFalse(readable("action", "settings").isPresent());
        assertFalse(readable("action", "login").isPresent());
        assertFalse(readable("action", "adminUsers").isPresent());
        assertFalse(readable("action", "postDetail").isPresent());
        assertFalse(readable("action", "postDetail", "postSlug", "").isPresent());
        assertFalse(readable("action", "postDetail", "postSlug", "a/b").isPresent());
        assertFalse(readable("action", "postDetail", "postSlug", "..").isPresent());
        assertFalse(readable("action", "postDetail", "postSlug", "a\\b").isPresent());
        assertFalse(readable("action", "relatedPost").isPresent());
        assertFalse(readable("action", "relatedPost", "category", "a", "tag", "b").isPresent());
        assertFalse(readable("action", "relatedPost", "tag", "/a").isPresent());
        assertFalse(readable("action", "relatedPost", "tag", "a//b").isPresent());
        assertFalse(readable("action", "relatedPost", "tag", "a/../b").isPresent());
        assertFalse(readable("action", "userProfile", "userLogin", "a/b").isPresent());
        assertFalse(readable("action", "userProfile", "userLogin", "a\nb").isPresent());
        assertFalse(readable("action", "archive", "year", "2022").isPresent());
        assertFalse(readable("action", "archive", "year", "2022", "month", "13").isPresent());
        assertFalse(readable("action", "archive", "year", "999", "month", "1").isPresent());
        assertFalse(readable("action", "archive", "year", "x", "month", "1").isPresent());
    }

    @Test
    void testValuesAreEncodedAsUtf8PathSegments() {
        assertEquals("/post/%D0%BF%D1%80%D0%B8%D0%B2%D0%B5%D1%82", Routes.post("привет"));
        assertEquals("/tag/Big%20Data", Routes.tag("Big Data"));
        assertEquals("/tag/C%2B%2B", Routes.tag("C++"));
        assertEquals("/tag/C%23", Routes.tag("C#"));
        assertEquals("/tag/100%25", Routes.tag("100%"));
        assertEquals("/tag/.NET", Routes.tag(".NET"));
        assertEquals("/tag/%2Anix", Routes.tag("*nix"));
        assertEquals("/tag/CI/CD", Routes.tag("CI/CD"));
        assertEquals("/tag/a%3Fb%26c%3Dd%23e%3Bf", Routes.tag("a?b&c=d#e;f"));
        assertEquals("/category/develop", Routes.category("develop"));
        assertEquals("/author/Andrey2008", Routes.author("Andrey2008"));
        assertEquals("/author/a%20b/posts", Routes.authorPosts("a b"));
        assertEquals("/author/%3Cb%3E/comments", Routes.authorComments("<b>"));
        assertEquals("/archive/2022/01", Routes.archive(2022, 1));
        assertEquals("/", Routes.home());
        assertEquals("/tags", Routes.tagIndex());
        assertEquals("/about", Routes.about());
        assertEquals("/search", Routes.search());
        assertEquals("/feed.xml", Routes.feed());
        assertEquals("/sitemap.xml", Routes.sitemap());
    }

    @Test
    void testAValueThatCannotBeAPathKeepsTheControllersAddress() {
        assertEquals("/controller?action=postDetail&postSlug=a%2Fb", Routes.post("a/b"));
        assertEquals("/controller?action=relatedPost&tag=..", Routes.tag(".."));
        assertEquals("/controller?action=relatedPost&tag=a%2F%2Fb", Routes.tag("a//b"));
        assertEquals("/controller?action=userProfile&userLogin=a%2Fb", Routes.author("a/b"));
        assertEquals("/controller?action=userPost&userLogin=a%5Cb", Routes.authorPosts("a\\b"));
        assertEquals("/controller?action=archive&year=99999&month=1", Routes.archive(99999, 1));
    }

    @Test
    void testEveryBuiltPathResolvesToTheValueItWasBuiltFrom() {
        List<String> values = Arrays.asList("597959", "привет-мир", "Расширенный материал", "Big Data", "C++", "C#",
                ".NET", "*nix", "100%", "50% off", "a+b", "a b+c", "x;y", "a?b", "a&b=c", "#hash", "'quote\"", "<b>",
                "émigré", "日本語", "😀", "...", ".a", "a.", "~user", "%2F", "%", "CI/CD", "a/b/c");
        for (String value : values) {
            if (!value.contains("/")) {
                assertRoute(decoded(Routes.post(value)), "postDetail", "postSlug", value);
                assertRoute(decoded(Routes.category(value)), "relatedPost", "category", value);
                assertRoute(decoded(Routes.author(value)), "userProfile", "userLogin", value);
                assertRoute(decoded(Routes.authorPosts(value)), "userPost", "userLogin", value);
                assertRoute(decoded(Routes.authorComments(value)), "userComment", "userLogin", value);
            }
            assertRoute(decoded(Routes.tag(value)), "relatedPost", "tag", value);
            assertTrue(Routes.isReadableAddress(Routes.tag(value)), value);
        }
        for (int month = 1; month <= 12; month++) {
            assertRoute(decoded(Routes.archive(2021, month)), "archive", "year", "2021", "month", String.valueOf(month));
        }
    }

    @Test
    void testEveryRouteGivesBackItsPath() {
        for (String path : Arrays.asList("/", "/post/597959", "/category/develop", "/tag/Big%20Data", "/tag/CI/CD",
                "/author/writer", "/author/writer/posts", "/author/writer/comments", "/archive/2022/01", "/tags",
                "/about", "/search", "/feed.xml", "/sitemap.xml", "/robots.txt")) {
            Route route = Routes.resolve(decoded(path)).get();
            Map<String, String> parameters = new LinkedHashMap<>(route.getParameters());
            parameters.put("action", route.getAction());
            assertEquals(Optional.of(path), Routes.readable(parameters::get), path);
        }
    }

    @Test
    void testReadableAddressesAreRecognisedAsBrowsersSendThem() {
        for (String address : Arrays.asList("/", "/?page=2", "/post/597959", "/post/%D0%BF%D1%80%D0%B8",
                "/tag/Big%20Data?page=2", "/tag/C++", "/tag/C%2B%2B", "/tag/CI/CD", "/tag/100%25",
                "/author/writer/posts", "/archive/2022/01", "/tags", "/about", "/search?q=java+8&page=2",
                "/category/develop")) {
            assertTrue(Routes.isReadableAddress(address), address);
        }
    }

    @Test
    void testOtherAddressesAreNotReadable() {
        for (String address : Arrays.asList(null, "", "post/1", "//evil.example/post/1", "/post//1",
                "/post/1/", "/post/a%2Fb", "/post/a%2fb", "/post/a%5Cb", "/post/%2E%2E", "/post/%2e", "/tag/a/%2E%2E/b",
                "/post/..", "/post/a\\b", "/post/a b", "/post/a\"b", "/post/a<b", "/post/%", "/post/%4", "/post/%ZZ",
                "/post/%C3%28", "/post/привет", "/unknown", "/controller", "/controller?action=postDetail",
                "/post/1?x=<script>", "/post/1?x=a b", "/post/1#frag", "/post/1\r\nSet-Cookie:x=y",
                "https://evil.example/", "/feed", "/archive/2022/1")) {
            assertFalse(Routes.isReadableAddress(address), String.valueOf(address));
        }
    }

    @Test
    void testTheControllersAddressEncodesItsParametersAsAFormWould() {
        assertEquals("/controller?action=relatedPost&tag=Big+Data",
                Routes.controller(params("action", "relatedPost", "tag", "Big Data")));
    }
}
