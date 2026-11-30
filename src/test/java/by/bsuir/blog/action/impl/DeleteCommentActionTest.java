package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

class DeleteCommentActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new DeleteCommentAction(this.blog.postCommentService);

    private final PostEntity post = this.blog.post("pools", this.blog.anna);
    private final PostCommentEntity byCarl = this.blog.comment(this.post, this.blog.carl, "by carl");
    private final PostCommentEntity byBoris = this.blog.comment(this.post, this.blog.boris, "by boris");

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    private ActionResult delete(SessionUser user, Object commentId) throws Exception {
        return this.action.execute(ActionFixture.request("POST", user).param(Action.COMMENT_ID, String.valueOf(commentId))
                .param(Action.SLUG_PARAM, "pools").proxy(), this.response.proxy());
    }

    private boolean exists(PostCommentEntity comment) throws Exception {
        return this.blog.comments.find(comment.getId()).isPresent();
    }

    @Test
    void testAuthorDeletesOwnCommentAndGoesBackToThePost() throws Exception {
        assertEquals(ActionResult.redirect("/controller?action=postDetail&postSlug=pools"), delete(this.blog.carl, this.byCarl.getId()));
        assertFalse(exists(this.byCarl));
        assertTrue(exists(this.byBoris));
    }

    @Test
    void testMemberCannotDeleteAnothersCommentEvenWithAForgedRequest() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"), delete(this.blog.carl, this.byBoris.getId()));
        assertEquals(HttpServletResponse.SC_FORBIDDEN, this.response.status());
        assertTrue(exists(this.byBoris));
        // the post's author is not the comment's author either
        delete(this.blog.anna, this.byBoris.getId());
        assertTrue(exists(this.byBoris));
    }

    @Test
    void testAdminDeletesAnyComment() throws Exception {
        delete(this.blog.admin, this.byBoris.getId());
        delete(this.blog.admin, this.byCarl.getId());
        assertTrue(this.blog.comments.rows().isEmpty());
    }

    @Test
    void testUnknownOrMalformedIdIsNotFound() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), delete(this.blog.admin, 999));
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), delete(this.blog.admin, "abc"));
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), delete(this.blog.admin, -1));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertEquals(2, this.blog.comments.rows().size());
    }

}
