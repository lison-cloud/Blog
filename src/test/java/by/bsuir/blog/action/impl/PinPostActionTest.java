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
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.view.Notice;

/** Pinning and unpinning; that only admins may, by POST with the token, is CompositionRootTest's */
class PinPostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action pin = new PinPostAction(this.blog.postService, true);
    private final Action unpin = new PinPostAction(this.blog.postService, false);
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    private FakeHttpServletRequest request(String postId) {
        FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.admin);
        return postId == null ? request : request.param(Action.POST_ID, postId);
    }

    @Test
    void testPinningMarksThePostAndGoesBackToItWithANotice() throws Exception {
        PostEntity post = this.blog.post("pools and threads", this.blog.anna);
        FakeHttpServletRequest request = request(String.valueOf(post.getId()));

        ActionResult result = this.pin.execute(request.proxy(), this.response.proxy());

        assertEquals(ActionResult.redirect("/controller?action=postDetail&postSlug=pools+and+threads"), result);
        assertTrue(this.blog.posts.getBySlug("pools and threads").get().isPinned());
        Notice notice = (Notice) request.session().proxy().getAttribute(Notice.ATTRIBUTE);
        assertEquals("blog.postpinned", notice.getKey());
        assertEquals("Title of pools and threads", notice.getArgs().get(0));
        assertEquals(1, this.blog.posts.pinnedUpdates);
    }

    @Test
    void testUnpinningClearsTheMark() throws Exception {
        PostEntity post = this.blog.post("pools", this.blog.anna);
        post.setPinned(true);
        FakeHttpServletRequest request = request(String.valueOf(post.getId()));

        this.unpin.execute(request.proxy(), this.response.proxy());

        assertFalse(this.blog.posts.getBySlug("pools").get().isPinned());
        assertEquals("blog.postunpinned", ((Notice) request.session().proxy().getAttribute(Notice.ATTRIBUTE)).getKey());
    }

    @Test
    void testADraftOrAScheduledPostCanBePinnedAndStaysHiddenFromTheFeed() throws Exception {
        PostEntity draft = this.blog.draft("secret", this.blog.anna);
        PostEntity later = this.blog.scheduled("later", this.blog.anna);
        this.blog.post("public", this.blog.boris);

        this.pin.execute(request(String.valueOf(draft.getId())).proxy(), this.response.proxy());
        this.pin.execute(request(String.valueOf(later.getId())).proxy(), this.response.proxy());

        assertTrue(draft.isPinned());
        assertTrue(later.isPinned());
        assertEquals(1, this.blog.postService.getFeed(1).get().getItems().size());
        assertEquals("public", this.blog.postService.getFeed(1).get().getItems().get(0).getSlug());
    }

    @Test
    void testAMissingOrMalformedPostIsNotFound() throws Exception {
        for (String id : new String[] { null, "", "abc", "0", "-3", "999" }) {
            FakeHttpServletResponse response = new FakeHttpServletResponse();

            ActionResult result = this.pin.execute(request(id).proxy(), response.proxy());

            assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), result, String.valueOf(id));
            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        }
        assertEquals(0, this.blog.posts.pinnedUpdates);
    }
}
