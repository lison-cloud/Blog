package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

class DeletePostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new DeletePostAction(this.blog.postService);
    private final PostEntity pools = this.blog.post("pools", this.blog.anna);
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    DeletePostActionTest() {
        this.blog.comment(this.pools, this.blog.carl, "a comment");
    }

    private ActionResult confirm(SessionUser user, String slug, FakeHttpServletRequest[] out) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("GET", user).param(Action.SLUG_PARAM, slug);
        out[0] = request;
        return this.action.execute(request.proxy(), this.response.proxy());
    }

    private ActionResult delete(SessionUser user, Object postId) throws Exception {
        return this.action.execute(ActionFixture.request("POST", user).param(Action.POST_ID, String.valueOf(postId))
                .proxy(), this.response.proxy());
    }

    private boolean exists() throws Exception {
        return this.blog.posts.find(this.pools.getId()).isPresent();
    }

    @Test
    void testGetOnlyAsksForConfirmation() throws Exception {
        FakeHttpServletRequest[] request = new FakeHttpServletRequest[1];

        assertEquals(ActionResult.forward("/WEB-INF/pages/postDelete.jsp"), confirm(this.blog.anna, "pools", request));
        assertEquals(this.pools.getId(), ((Post) request[0].attribute("post")).getId());
        assertTrue(exists());
        assertEquals(ActionResult.forward("/WEB-INF/pages/postDelete.jsp"), confirm(this.blog.admin, "pools", request));
        assertTrue(exists());
    }

    @Test
    void testAuthorDeletesOwnPostWithItsCommentsAndGoesToTheirList() throws Exception {
        assertEquals(ActionResult.redirect("/controller?action=userPost&userLogin=anna"), delete(this.blog.anna, this.pools.getId()));
        assertFalse(exists());
        assertTrue(this.blog.comments.rows().isEmpty());
    }

    @Test
    void testAdminDeletesAnotherMembersPostAndGoesHome() throws Exception {
        assertEquals(ActionResult.home(), delete(this.blog.admin, this.pools.getId()));
        assertFalse(exists());
    }

    @Test
    void testAnotherWriterIsForbiddenInBothSteps() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"), confirm(this.blog.boris, "pools", new FakeHttpServletRequest[1]));
        assertEquals(HttpServletResponse.SC_FORBIDDEN, this.response.status());
        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"), delete(this.blog.boris, this.pools.getId()));
        assertTrue(exists());
    }

    @Test
    void testUnknownPostIsNotFound() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), confirm(this.blog.anna, "nothing", new FakeHttpServletRequest[1]));
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), delete(this.blog.anna, 999));
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), delete(this.blog.anna, "x"));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertTrue(exists());
    }

    @Test
    void testSomeoneElsesDraftIsNotFoundInBothStepsButAnAdminMayDeleteIt() throws Exception {
        PostEntity draft = this.blog.draft("secret", this.blog.anna);

        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), confirm(this.blog.boris, "secret", new FakeHttpServletRequest[1]));
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), delete(this.blog.boris, draft.getId()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertTrue(this.blog.posts.find(draft.getId()).isPresent());

        assertEquals(ActionResult.home(), delete(this.blog.admin, draft.getId()));
        assertFalse(this.blog.posts.find(draft.getId()).isPresent());
    }
}
