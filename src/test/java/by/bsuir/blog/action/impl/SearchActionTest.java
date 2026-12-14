package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.security.SessionUser;

class SearchActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new SearchAction(this.blog.postService);

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    SearchActionTest() {
        this.blog.post("pools", this.blog.anna);
        this.blog.draft("secret-pools", this.blog.anna);
        this.blog.scheduled("later-pools", this.blog.anna);
        this.blog.post("other", this.blog.boris);
    }

    private FakeHttpServletRequest search(String text, SessionUser viewer) {
        FakeHttpServletRequest request = viewer == null ? FakeHttpServletRequest.get().session(new FakeHttpSession())
                : ActionFixture.request("GET", viewer);
        request.param("action", "search");
        return text == null ? request : request.param(Action.SEARCH_TEXT, text);
    }

    @SuppressWarnings("unchecked")
    private List<String> found(FakeHttpServletRequest request) throws Exception {
        assertEquals(SearchAction.VIEW, this.action.execute(request.proxy(), this.response.proxy()));
        List<Post> posts = (List<Post>) request.attribute("posts");
        return posts.stream().map(Post::getSlug).collect(Collectors.toList());
    }

    @Test
    void testWithoutATextShowsTheHintAndSearchesNothing() throws Exception {
        for (String text : new String[] { null, "", "   " }) {
            FakeHttpServletRequest request = search(text, null);

            assertEquals(SearchAction.VIEW, this.action.execute(request.proxy(), this.response.proxy()));
            assertNull(request.attribute("posts"));
            assertNull(request.attribute("searchText"));
        }
        assertEquals(0, this.blog.posts.countQueries);
    }

    @Test
    void testAnonymousReadersFindPublishedPostsOnly() throws Exception {
        FakeHttpServletRequest request = search("  pools ", null);

        assertEquals(Arrays.asList("pools"), found(request));
        assertEquals("pools", request.attribute("searchText"));
    }

    @Test
    void testTheAuthorAlsoFindsTheirDraftsAndScheduledPosts() throws Exception {
        assertEquals(Arrays.asList("later-pools", "secret-pools", "pools"), found(search("POOLS", this.blog.anna)));
        assertEquals(Arrays.asList("pools"), found(search("pools", this.blog.boris)));
    }

    @Test
    void testAPagePastTheLastIsNotFound() throws Exception {
        FakeHttpServletRequest request = search("pools", null).param(Action.PAGE_PARAM, "2");

        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
    }
}
