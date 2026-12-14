package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Post;

class SendCommentActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new SendCommentAction(this.blog.postCommentService, this.blog.postService);

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    SendCommentActionTest() {
        this.blog.post("pools", this.blog.anna);
    }

    /** A comment from the logged-in user carl */
    private FakeHttpServletRequest comment(String slug, String text) {
        return ActionFixture.request("POST", this.blog.carl).param(Action.SLUG_PARAM, slug)
                .param(Action.COMMENT_CONTENT, text);
    }

    @Test
    void testCommentIsStoredUnderTheSessionUserAndGoesBackToThePost() throws Exception {
        ActionResult view = this.action.execute(comment("pools", "Nice post").proxy(), this.response.proxy());

        assertEquals(ActionResult.redirect("/controller?action=postDetail&postSlug=pools"), view);
        assertEquals(HttpServletResponse.SC_OK, this.response.status());
        assertEquals("Nice post", this.blog.comments.rows().get(0).getText());
        assertEquals(this.blog.carl.getId(), this.blog.comments.rows().get(0).getUserId());
    }

    @Test
    void testCommentOnAMissingPostIsNotFound() throws Exception {
        ActionResult view = this.action.execute(comment("no-such-post", "Nice post").proxy(), this.response.proxy());

        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), view);
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertTrue(this.blog.comments.rows().isEmpty());
    }

    @Test
    void testCommentOnSomeoneElsesDraftIsNotFound() throws Exception {
        this.blog.draft("secret", this.blog.anna);

        ActionResult view = this.action.execute(comment("secret", "Nice post").proxy(), this.response.proxy());

        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), view);
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertTrue(this.blog.comments.rows().isEmpty());
    }

    @Test
    void testAuthorMayCommentOnTheirDraft() throws Exception {
        this.blog.draft("secret", this.blog.anna);
        FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.anna)
                .param(Action.SLUG_PARAM, "secret").param(Action.COMMENT_CONTENT, "Note to self");

        ActionResult view = this.action.execute(request.proxy(), this.response.proxy());

        assertEquals(ActionResult.redirect("/controller?action=postDetail&postSlug=secret"), view);
        assertEquals(this.blog.anna.getId(), this.blog.comments.rows().get(0).getUserId());
    }

    @Test
    void testBlankCommentShowsThePostWithTheMessageAndTheTypedText() throws Exception {
        FakeHttpServletRequest request = comment("pools", "  \n ");

        ActionResult view = this.action.execute(request.proxy(), this.response.proxy());

        assertEquals(ActionResult.forward("/WEB-INF/pages/postDetail.jsp"), view);
        assertEquals("pools", ((Post) request.attribute("post")).getSlug());
        assertEquals(true, request.attribute("comment_failure"));
        assertEquals("blog.commentinvalid", request.attribute("failure_message"));
        assertEquals("  \n ", request.attribute("commentText"));
        assertTrue(this.blog.comments.rows().isEmpty());
    }

}
