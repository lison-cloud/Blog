package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

/** Editing one's own comment: {@link EditCommentAction} (the form) and {@link UpdateCommentAction} (the POST) */
class CommentEditActionsTest {

    private static final ActionResult FORM = ActionResult.forward("/WEB-INF/pages/commentEdit.jsp");
    private static final ActionResult NOT_FOUND = ActionResult.forward("/WEB-INF/pages/notFound.jsp");
    private static final ActionResult FORBIDDEN = ActionResult.forward("/WEB-INF/pages/forbidden.jsp");

    private final ActionFixture blog = new ActionFixture();
    private final Action edit = new EditCommentAction(this.blog.postCommentService, this.blog.postService);
    private final Action update = new UpdateCommentAction(this.blog.postCommentService, this.blog.postService);

    private final PostEntity post = this.blog.post("pools", this.blog.anna);
    private final PostCommentEntity byCarl = this.blog.comment(this.post, this.blog.carl, "by carl");
    private final PostEntity draft = this.blog.draft("secret", this.blog.anna);
    private final PostCommentEntity onDraft = this.blog.comment(this.draft, this.blog.anna, "on her draft");

    private FakeHttpServletResponse response = new FakeHttpServletResponse();

    private FakeHttpServletRequest request(String method, SessionUser user, Object commentId) {
        return ActionFixture.request(method, user).param(Action.COMMENT_ID, String.valueOf(commentId));
    }

    private ActionResult run(Action action, FakeHttpServletRequest request) throws Exception {
        this.response = new FakeHttpServletResponse();
        return action.execute(request.proxy(), this.response.proxy());
    }

    private ActionResult save(SessionUser user, Object commentId, String text) throws Exception {
        return run(this.update, request("POST", user, commentId).param(Action.COMMENT_CONTENT, text));
    }

    @Test
    void testTheAuthorGetsTheFormWithTheCommentAndItsPost() throws Exception {
        FakeHttpServletRequest request = request("GET", this.blog.carl, this.byCarl.getId());

        assertEquals(FORM, run(this.edit, request));

        assertEquals("by carl", ((PostComment) request.attribute("comment")).getText());
        assertNotNull(request.attribute("post"));
    }

    @Test
    void testTheAuthorSavesANewTextAndGoesBackToTheComment() throws Exception {
        assertEquals(ActionResult.redirect("/controller?action=postDetail&postSlug=pools#comment-" + this.byCarl.getId()),
                save(this.blog.carl, this.byCarl.getId(), "by carl, edited"));

        assertEquals("by carl, edited", this.byCarl.getText());
        assertNotNull(this.byCarl.getUpdatedAt());
    }

    @Test
    void testNobodyButTheAuthorMayEditNotEvenAnAdminOrThePostsAuthor() throws Exception {
        for (SessionUser other : new SessionUser[] { this.blog.boris, this.blog.anna, this.blog.admin }) {
            assertEquals(FORBIDDEN, run(this.edit, request("GET", other, this.byCarl.getId())), other.getLogin());
            assertEquals(HttpServletResponse.SC_FORBIDDEN, this.response.status());
            assertEquals(FORBIDDEN, save(other, this.byCarl.getId(), "forged"), other.getLogin());
            assertEquals(HttpServletResponse.SC_FORBIDDEN, this.response.status());
        }
        assertEquals("by carl", this.byCarl.getText());
        assertNull(this.byCarl.getUpdatedAt());
    }

    @Test
    void testABlankTextShowsTheFormAgainWithItsMessage() throws Exception {
        FakeHttpServletRequest request = request("POST", this.blog.carl, this.byCarl.getId())
                .param(Action.COMMENT_CONTENT, "  \n ");

        assertEquals(FORM, run(this.update, request));

        assertEquals(true, request.attribute("comment_failure"));
        assertEquals("blog.commentinvalid", request.attribute("failure_message"));
        assertEquals("  \n ", request.attribute("commentText"));
        assertEquals("by carl", this.byCarl.getText());
    }

    @Test
    void testAnUnknownOrMalformedCommentIsNotFound() throws Exception {
        for (Object id : new Object[] { 999, "abc", -1 }) {
            assertEquals(NOT_FOUND, run(this.edit, request("GET", this.blog.carl, id)), String.valueOf(id));
            assertEquals(NOT_FOUND, save(this.blog.carl, id, "text"), String.valueOf(id));
            assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        }
    }

    /** A comment on a draft is not revealed to those who may not see the draft: 404 before 403 */
    @Test
    void testACommentOnAPostTheUserMayNotSeeIsNotFound() throws Exception {
        assertEquals(NOT_FOUND, run(this.edit, request("GET", this.blog.carl, this.onDraft.getId())));
        assertEquals(NOT_FOUND, save(this.blog.boris, this.onDraft.getId(), "forged"));
        // its author may still edit it
        assertEquals(FORM, run(this.edit, request("GET", this.blog.anna, this.onDraft.getId())));
        assertEquals("on her draft", this.onDraft.getText());
    }
}
