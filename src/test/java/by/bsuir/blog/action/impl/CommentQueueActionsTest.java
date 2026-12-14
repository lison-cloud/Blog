package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.view.Notice;

/** The admin's moderation queue (decision 11): the list, Approve and Delete */
class CommentQueueActionsTest {

    private final ActionFixture blog = new ActionFixture();
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    private final PostEntity pools = this.blog.post("pools", this.blog.anna);
    /** carl (role user) has no approved comment: this one waits */
    private final PostCommentEntity waiting = this.blog.waitingComment(this.pools, this.blog.carl, "spam?");
    private final PostCommentEntity approved = this.blog.comment(this.pools, this.blog.boris, "fine");

    private Notice lastNotice;

    private static List<String> texts(List<PostComment> comments) {
        return comments.stream().map(PostComment::getText).collect(Collectors.toList());
    }

    private PostCommentEntity stored(String text) {
        return this.blog.comments.rows().stream().filter(c -> c.getText().equals(text)).findFirst().get();
    }

    /** The comments an anonymous reader sees under the post */
    private List<String> shownComments() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(new FakeHttpSession())
                .param(Action.SLUG_PARAM, "pools");
        new PostDetailAction(this.blog.postService, this.blog.reactionService, this.blog.sidebar).execute(request.proxy(), this.response.proxy());
        return texts(((Post) request.attribute("post")).getComments());
    }

    /** Runs an admin's POST on the comment, with the queue's page, and keeps the notice it leaves */
    private ActionResult admin(Action action, long commentId, String page) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.admin)
                .param(Action.COMMENT_ID, "" + commentId);
        if (page != null) {
            request.param("page", page);
        }
        ActionResult result = action.execute(request.proxy(), this.response.proxy());
        this.lastNotice = (Notice) request.session().attribute(Notice.ATTRIBUTE);
        return result;
    }

    @Test
    void testTheQueueListsTheWaitingCommentsWithTheirPost() throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("GET", this.blog.admin);

        assertEquals(AdminCommentsAction.VIEW,
                new AdminCommentsAction(this.blog.postCommentService).execute(request.proxy(), this.response.proxy()));

        @SuppressWarnings("unchecked")
        List<PostComment> comments = (List<PostComment>) request.attribute("comments");
        assertEquals(Arrays.asList("spam?"), texts(comments));
        assertEquals("pools", comments.get(0).getPostSlug());
        assertEquals("Title of pools", comments.get(0).getPostTitle());
        assertEquals("carl", comments.get(0).getUserLogin());
        assertEquals(1, ((Page<?>) request.attribute("listPage")).getNumber());
    }

    @Test
    void testAQueuePagePastTheLastGoesBackToTheFirstAndAMalformedOneIsNotFound() throws Exception {
        Action queue = new AdminCommentsAction(this.blog.postCommentService);
        FakeHttpServletRequest past = ActionFixture.request("GET", this.blog.admin).param("page", "2");
        assertEquals(AdminCommentsAction.PAGE, queue.execute(past.proxy(), this.response.proxy()));

        FakeHttpServletRequest malformed = ActionFixture.request("GET", this.blog.admin).param("page", "x");
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), queue.execute(malformed.proxy(), this.response.proxy()));
    }

    @Test
    void testApproveShowsTheCommentAndGoesBackToTheQueuesPageWithANotice() throws Exception {
        ActionResult result = admin(new ApproveCommentAction(this.blog.postCommentService), this.waiting.getId(), "3");

        assertEquals(ActionResult.redirect("/controller?action=adminComments&page=3"), result);
        assertTrue(stored("spam?").isApproved());
        assertEquals("blog.moderation.approved", this.lastNotice.getKey());
        assertEquals(Arrays.asList("carl"), this.lastNotice.getArgs());
        assertEquals(Arrays.asList("spam?", "fine"), shownComments());

        // a second click, or another admin's: the comment no longer waits
        admin(new ApproveCommentAction(this.blog.postCommentService), this.waiting.getId(), null);
        assertEquals("blog.moderation.gone", this.lastNotice.getKey());
        assertTrue(this.lastNotice.isFailure());
    }

    @Test
    void testDeleteFromTheQueueDeletesOnlyAWaitingComment() throws Exception {
        ActionResult result = admin(new DeleteWaitingCommentAction(this.blog.postCommentService), this.waiting.getId(), "1");

        assertEquals(ActionResult.redirect("/controller?action=adminComments"), result);
        assertFalse(this.blog.comments.find(this.waiting.getId()).isPresent());
        assertEquals("blog.moderation.deleted", this.lastNotice.getKey());
        assertEquals(Arrays.asList("carl"), this.lastNotice.getArgs());

        admin(new DeleteWaitingCommentAction(this.blog.postCommentService), this.approved.getId(), null);
        assertTrue(this.blog.comments.find(this.approved.getId()).isPresent(), "an approved comment stays");
        assertEquals("blog.moderation.gone", this.lastNotice.getKey());
    }

    @Test
    void testAMissingOrMalformedIdIsNotFound() throws Exception {
        for (Action action : new Action[] { new ApproveCommentAction(this.blog.postCommentService),
                new DeleteWaitingCommentAction(this.blog.postCommentService) }) {
            FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.admin).param(Action.COMMENT_ID, "x");
            assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), action.execute(request.proxy(), this.response.proxy()));
        }
    }
}
