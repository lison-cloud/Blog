package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

class EditPostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new EditPostAction(this.blog.postService, this.blog.categoryService);
    private final PostEntity post = this.blog.post("pools", this.blog.anna);
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    private FakeHttpServletRequest edit(SessionUser user, String slug) {
        return ActionFixture.request("GET", user).param(Action.SLUG_PARAM, slug);
    }

    @Test
    void testAuthorGetsTheEditorFilledWithThePost() throws Exception {
        FakeHttpServletRequest request = edit(this.blog.anna, "pools");

        assertEquals(ActionResult.forward("/WEB-INF/pages/postWrite.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        Post shown = (Post) request.attribute("post");
        assertEquals(this.post.getId(), shown.getId());
        assertEquals("Title of pools", shown.getTitle());
        assertEquals("", request.attribute("postTags"));
    }

    @Test
    void testAnotherWriterOrAnAdminIsForbidden() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"),
                this.action.execute(edit(this.blog.boris, "pools").proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_FORBIDDEN, this.response.status());
        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"),
                this.action.execute(edit(this.blog.admin, "pools").proxy(), this.response.proxy()));
    }

    @Test
    void testUnknownPostIsNotFound() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                this.action.execute(edit(this.blog.anna, "nothing").proxy(), this.response.proxy()));
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                this.action.execute(edit(this.blog.anna, null).proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
    }

    @Test
    void testSomeoneElsesDraftIsNotFoundRatherThanForbidden() throws Exception {
        this.blog.draft("secret", this.blog.anna);

        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                this.action.execute(edit(this.blog.boris, "secret").proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertEquals(ActionResult.forward("/WEB-INF/pages/postWrite.jsp"),
                this.action.execute(edit(this.blog.anna, "secret").proxy(), this.response.proxy()));
    }
}
