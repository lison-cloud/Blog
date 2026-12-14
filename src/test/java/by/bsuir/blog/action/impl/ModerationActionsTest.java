package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.view.Notice;

/**
 * Comment moderation of new members (decision 11) through the actions: who is held, and who sees a
 * waiting comment where (CommentQueueActionsTest has the admin's queue)
 */
class ModerationActionsTest {

    private final ActionFixture blog = new ActionFixture();
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    private final PostEntity pools = this.blog.post("pools", this.blog.anna);
    private final PostEntity other = this.blog.post("other", this.blog.anna);
    /** carl (role user) has no approved comment: this one waits */
    private final PostCommentEntity waiting = this.blog.waitingComment(this.pools, this.blog.carl, "spam?");
    private final PostCommentEntity approved = this.blog.comment(this.pools, this.blog.boris, "fine");

    private Notice lastNotice;

    private static FakeHttpServletRequest get(SessionUser viewer) {
        return viewer == null ? FakeHttpServletRequest.get().session(new FakeHttpSession())
                : ActionFixture.request("GET", viewer);
    }

    private List<String> shownComments(SessionUser viewer) throws Exception {
        FakeHttpServletRequest request = get(viewer).param(Action.SLUG_PARAM, "pools");
        new PostDetailAction(this.blog.postService, this.blog.reactionService, this.blog.sidebar).execute(request.proxy(), this.response.proxy());
        return texts(((Post) request.attribute("post")).getComments());
    }

    private static List<String> texts(List<PostComment> comments) {
        return comments.stream().map(PostComment::getText).collect(Collectors.toList());
    }

    private ActionResult send(SessionUser user, String text) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("POST", user).param(Action.SLUG_PARAM, "pools")
                .param(Action.COMMENT_CONTENT, text);
        ActionResult result = new SendCommentAction(this.blog.postCommentService, this.blog.postService)
                .execute(request.proxy(), this.response.proxy());
        this.lastNotice = (Notice) request.session().attribute(Notice.ATTRIBUTE);
        return result;
    }

    private PostCommentEntity stored(String text) {
        return this.blog.comments.rows().stream().filter(c -> c.getText().equals(text)).findFirst().get();
    }

    @Test
    void testAWaitingCommentIsShownOnlyToItsAuthorAndAdmins() throws Exception {
        assertEquals(Arrays.asList("fine"), shownComments(null));
        assertEquals(Arrays.asList("fine"), shownComments(this.blog.anna), "not to the post's author");
        assertEquals(Arrays.asList("fine"), shownComments(this.blog.boris));
        assertEquals(Arrays.asList("spam?", "fine"), shownComments(this.blog.carl));
        assertEquals(Arrays.asList("spam?", "fine"), shownComments(this.blog.admin));
    }

    @Test
    void testAMembersCommentIsHeldUntilOneIsApprovedAndSaysSo() throws Exception {
        assertEquals(ActionResult.redirect("/post/pools"), send(this.blog.carl, "second try"));
        assertFalse(stored("second try").isApproved());
        assertEquals("blog.comment.waiting.sent", this.lastNotice.getKey());
        assertFalse(this.lastNotice.isFailure());

        // an admin approves the first one: the next comment appears at once, without a notice
        this.blog.postCommentService.approve(this.waiting.getId());
        send(this.blog.carl, "third");
        assertTrue(stored("third").isApproved());
        assertNull(this.lastNotice);
        assertFalse(stored("second try").isApproved(), "sent before the approval: still waiting");
    }

    @Test
    void testWritersAndAdminsAreNeverHeld() throws Exception {
        send(this.blog.anna, "by a writer without comments");
        assertNull(this.lastNotice);
        send(this.blog.admin, "by the admin");
        assertNull(this.lastNotice);

        assertTrue(stored("by a writer without comments").isApproved());
        assertTrue(stored("by the admin").isApproved());
    }

    @Test
    void testCardsCountOnlyApprovedComments() throws Exception {
        Post card = this.blog.postService.getLatestPost(1).get().getItems().stream()
                .filter(p -> p.getSlug().equals("pools")).findFirst().get();
        assertEquals(1, card.getCommentCount());
    }

    @Test
    void testTheCommentsTabShowsAWaitingCommentOnlyToItsAuthorAndAdmins() throws Exception {
        this.blog.comment(this.other, this.blog.carl, "approved elsewhere");
        for (SessionUser viewer : Arrays.asList(null, this.blog.anna, this.blog.carl, this.blog.admin)) {
            FakeHttpServletRequest request = get(viewer).param(Action.USER_LOGIN, "carl");
            new UserCommentAction(this.blog.postService, this.blog.userService()).execute(request.proxy(),
                    this.response.proxy());
            @SuppressWarnings("unchecked")
            List<Post> posts = (List<Post>) request.attribute("posts");
            List<String> shown = new ArrayList<>();
            posts.forEach(post -> shown.addAll(texts(post.getComments())));
            boolean maySee = viewer == this.blog.carl || viewer == this.blog.admin;
            // a post where carl has only a waiting comment is not listed for the others
            assertEquals(maySee ? Arrays.asList("approved elsewhere", "spam?") : Arrays.asList("approved elsewhere"),
                    shown, String.valueOf(viewer));
            assertEquals(maySee ? 2 : 1, posts.size(), String.valueOf(viewer));
        }
    }

    @Test
    void testSomeoneElsesWaitingCommentCannotBeEditedOrDeletedAndIsNotRevealed() throws Exception {
        for (Action action : new Action[] { new EditCommentAction(this.blog.postCommentService, this.blog.postService),
                new DeleteCommentAction(this.blog.postCommentService) }) {
            FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.boris)
                    .param(Action.COMMENT_ID, "" + this.waiting.getId());
            FakeHttpServletResponse refused = new FakeHttpServletResponse();
            assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                    action.execute(request.proxy(), refused.proxy()));
            assertEquals(HttpServletResponse.SC_NOT_FOUND, refused.status(), "404, not 403");
        }
        assertTrue(this.blog.comments.find(this.waiting.getId()).isPresent());

        // its author edits it (it keeps waiting); an admin may delete it under the post too
        FakeHttpServletRequest edit = ActionFixture.request("GET", this.blog.carl)
                .param(Action.COMMENT_ID, "" + this.waiting.getId());
        assertEquals(ActionResult.forward("/WEB-INF/pages/commentEdit.jsp"),
                new EditCommentAction(this.blog.postCommentService, this.blog.postService).execute(edit.proxy(),
                        this.response.proxy()));
        FakeHttpServletRequest delete = ActionFixture.request("POST", this.blog.admin)
                .param(Action.COMMENT_ID, "" + this.waiting.getId()).param(Action.SLUG_PARAM, "pools");
        assertEquals(ActionResult.redirect("/post/pools"),
                new DeleteCommentAction(this.blog.postCommentService).execute(delete.proxy(), this.response.proxy()));
        assertFalse(this.blog.comments.find(this.waiting.getId()).isPresent());
    }
}
