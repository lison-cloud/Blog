package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;

class RobotsActionTest {

    private static String run(FakeHttpServletRequest request) throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        assertEquals(ActionResult.written(), new RobotsAction().execute(request.proxy(), response.proxy()));
        assertEquals("text/plain; charset=UTF-8", response.contentType());
        assertNull(request.session(), "robots.txt opens no session");
        return response.body();
    }

    @Test
    void testAllowsTheReadingPagesDisallowsTheControllerAndNamesTheSitemap() throws Exception {
        assertEquals("User-agent: *\n"
                + "Allow: /blog/\n"
                + "Disallow: /blog/controller\n"
                + "Disallow: /blog/search\n"
                + "Disallow: /blog/health/\n"
                + "\n"
                + "Sitemap: https://blog.example.com/blog/sitemap.xml\n",
                run(FakeHttpServletRequest.get().server("https", "blog.example.com", 443)));
    }

    @Test
    void testFollowsTheContextPath() throws Exception {
        assertEquals("User-agent: *\n"
                + "Allow: /\n"
                + "Disallow: /controller\n"
                + "Disallow: /search\n"
                + "Disallow: /health/\n"
                + "\n"
                + "Sitemap: http://localhost:8080/sitemap.xml\n",
                run(FakeHttpServletRequest.get().contextPath("")));
    }
}
