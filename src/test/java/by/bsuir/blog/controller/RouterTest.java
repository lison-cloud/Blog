package by.bsuir.blog.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.routing.Routes;

class RouterTest {

    /** Routes the request with this servlet path and path info and returns what was forwarded */
    private static FakeHttpServletRequest route(FakeHttpServletRequest request, FakeHttpServletResponse response)
            throws Exception {
        new Router(null).service(request.proxy(), response.proxy());
        return request;
    }

    private static ServletRequest forwarded(String servletPath, String pathInfo) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        FakeHttpServletRequest request = route(FakeHttpServletRequest.get().path(servletPath, pathInfo), response);
        assertEquals("/controller", request.forwardedTo(), servletPath + pathInfo);
        assertEquals(HttpServletResponse.SC_OK, response.status());
        return request.forwardedRequest();
    }

    @Test
    void testEveryReadableAddressIsForwardedToTheControllerWithItsActionAndParameters() throws Exception {
        assertEquals("latestPost", forwarded("", "/").getParameter("action"));
        ServletRequest post = forwarded("/post", "/597959");
        assertEquals("postDetail", post.getParameter("action"));
        assertEquals("597959", post.getParameter("postSlug"));
        assertEquals("develop", forwarded("/category", "/develop").getParameter("category"));
        ServletRequest tag = forwarded("/tag", "/CI/CD");
        assertEquals("relatedPost", tag.getParameter("action"));
        assertEquals("CI/CD", tag.getParameter("tag"));
        assertEquals("userProfile", forwarded("/author", "/writer").getParameter("action"));
        assertEquals("userPost", forwarded("/author", "/writer/posts").getParameter("action"));
        ServletRequest comments = forwarded("/author", "/Андрей/comments");
        assertEquals("userComment", comments.getParameter("action"));
        assertEquals("Андрей", comments.getParameter("userLogin"));
        ServletRequest month = forwarded("/archive", "/2022/01");
        assertEquals("archive", month.getParameter("action"));
        assertEquals("2022", month.getParameter("year"));
        assertEquals("1", month.getParameter("month"));
        assertEquals("tags", forwarded("/tags", null).getParameter("action"));
        assertEquals("about", forwarded("/about", null).getParameter("action"));
        assertEquals("search", forwarded("/search", null).getParameter("action"));
        assertEquals("rss", forwarded("/feed.xml", null).getParameter("action"));
        assertEquals("sitemap", forwarded("/sitemap.xml", null).getParameter("action"));
        assertEquals("robots", forwarded("/robots.txt", null).getParameter("action"));
    }

    @Test
    void testTheQueryStringIsKeptButCannotOverrideThePath() throws Exception {
        FakeHttpServletRequest request = route(FakeHttpServletRequest.get().path("/post", "/a")
                .param("action", "deletePost").param("postSlug", "b").param("page", "2"),
                new FakeHttpServletResponse());
        ServletRequest forwarded = request.forwardedRequest();

        assertEquals("postDetail", forwarded.getParameter("action"));
        assertEquals("a", forwarded.getParameter("postSlug"));
        assertEquals("2", forwarded.getParameter("page"));
        assertArrayEquals(new String[] { "postDetail" }, forwarded.getParameterValues("action"));
        assertEquals(Arrays.asList("action", "postSlug", "page"), Collections.list(forwarded.getParameterNames()));
        assertEquals(3, forwarded.getParameterMap().size());
        assertNull(forwarded.getParameter("q"));
    }

    @Test
    void testTheSearchTextAndPageComeFromTheQuery() throws Exception {
        FakeHttpServletRequest request = route(FakeHttpServletRequest.get().path("/search", null).param("q", "big data")
                .param("page", "2"), new FakeHttpServletResponse());

        assertEquals("search", request.forwardedRequest().getParameter("action"));
        assertEquals("big data", request.forwardedRequest().getParameter("q"));
        assertEquals("2", request.forwardedRequest().getParameter("page"));
    }

    @Test
    void testAPostIsForwardedToo() throws Exception {
        // the controller refuses it (405) as it refuses a POST to the same page's controller address
        FakeHttpServletRequest request = route(FakeHttpServletRequest.post().path("/post", "/a"),
                new FakeHttpServletResponse());

        assertEquals("/controller", request.forwardedTo());
        assertEquals("POST", ((jakarta.servlet.http.HttpServletRequest) request.forwardedRequest()).getMethod());
    }

    @Test
    void testAnUnknownPathIsNotFound() throws Exception {
        for (String[] path : new String[][] { { "/post", null }, { "/post", "/" }, { "/post", "/a/b" },
                { "/tag", "/" }, { "/author", "/a/likes" }, { "/archive", "/2022/1" }, { "/archive", "/2022/13" },
                { "/category", null } }) {
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            FakeHttpServletRequest request = route(FakeHttpServletRequest.get().path(path[0], path[1]), response);

            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status(), path[0] + path[1]);
            assertTrue(response.isErrorSent());
            assertNull(request.forwardedTo());
        }
    }

    private static final Pattern ROUTER_MAPPING = Pattern.compile(
            "<servlet-mapping>\\s*<servlet-name>router</servlet-name>(.*?)</servlet-mapping>", Pattern.DOTALL);
    private static final Pattern URL_PATTERN = Pattern.compile("<url-pattern>([^<]*)</url-pattern>");

    @Test
    void testWebXmlMapsTheRouterToThePatternsOfTheRoutes() throws IOException {
        String webXml = new String(Files.readAllBytes(Paths.get("src", "main", "webapp", "WEB-INF", "web.xml")),
                StandardCharsets.UTF_8);
        Matcher mapping = ROUTER_MAPPING.matcher(webXml);
        assertTrue(mapping.find(), "web.xml maps the router");
        List<String> patterns = new ArrayList<>();
        Matcher pattern = URL_PATTERN.matcher(mapping.group(1));
        while (pattern.find()) {
            patterns.add(pattern.group(1));
        }
        assertEquals(Routes.URL_PATTERNS, patterns);
    }
}
