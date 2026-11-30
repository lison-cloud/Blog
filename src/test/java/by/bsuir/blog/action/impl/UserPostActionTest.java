package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

class UserPostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new UserPostAction(this.blog.postService, ActionFixture.userService());

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    UserPostActionTest() {
        this.blog.post("published", this.blog.anna);
        this.blog.draft("secret", this.blog.anna);
        this.blog.post("borises", this.blog.boris);
    }

    private FakeHttpServletRequest request(String login, SessionUser viewer) {
        FakeHttpServletRequest request = viewer == null ? FakeHttpServletRequest.get().session(new FakeHttpSession())
                : ActionFixture.request("GET", viewer);
        return request.param(Action.USER_LOGIN, login);
    }

    @SuppressWarnings("unchecked")
    private List<String> shown(FakeHttpServletRequest request) throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/userPost.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        return ((List<Post>) request.attribute("posts")).stream().map(Post::getSlug).collect(Collectors.toList());
    }

    @Test
    void testTheAuthorSeesTheirDrafts() throws Exception {
        assertEquals(Arrays.asList("secret", "published"), shown(request("anna", this.blog.anna)));
    }

    @Test
    void testOthersSeeOnlyThePublishedPosts() throws Exception {
        assertEquals(Arrays.asList("published"), shown(request("anna", null)));
        assertEquals(Arrays.asList("published"), shown(request("anna", this.blog.boris)));
        assertEquals(Arrays.asList("published"), shown(request("anna", this.blog.admin)));
    }

    @Test
    void testAnUnknownUserOrPageIsNotFound() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                this.action.execute(request("nobody", null).proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());

        FakeHttpServletResponse second = new FakeHttpServletResponse();
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                this.action.execute(request("anna", null).param(Action.PAGE_PARAM, "2").proxy(), second.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, second.status());
    }
}
