package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

/** Liking and unliking (S14); that only members may, by POST with the token, is CompositionRootTest's */
class LikePostActionTest {

    private static final ActionResult NOT_FOUND = ActionResult.forward("/WEB-INF/pages/notFound.jsp");

    private final ActionFixture blog = new ActionFixture();
    private final Action like = new LikePostAction(this.blog.postService, this.blog.reactionService, true);
    private final Action unlike = new LikePostAction(this.blog.postService, this.blog.reactionService, false);
    private final PostEntity pools = this.blog.post("pools", this.blog.anna);

    private ActionResult run(Action action, SessionUser user, Object postId) throws Exception {
        return run(action, user, postId, new FakeHttpServletResponse());
    }

    private ActionResult run(Action action, SessionUser user, Object postId, FakeHttpServletResponse response)
            throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("POST", user);
        if (postId != null) {
            request.param(Action.POST_ID, String.valueOf(postId));
        }
        return action.execute(request.proxy(), response.proxy());
    }

    private long likes(PostEntity post) throws Exception {
        return this.blog.reactionService.getReactions(post.getId(), 0).getLikes();
    }

    @Test
    void testAMemberLikesAPostOnceAndGoesBackToItsButtons() throws Exception {
        assertEquals(ActionResult.redirect("/post/pools#reactions"), run(this.like, this.blog.carl, this.pools.getId()));
        // a second like, by a second click or a resent form, changes nothing
        assertEquals(ActionResult.redirect("/post/pools#reactions"), run(this.like, this.blog.carl, this.pools.getId()));

        assertEquals(1, likes(this.pools));
        assertEquals(1, this.blog.reactions.likes().size());
        assertEquals(Instant.parse("2026-06-01T00:00:00Z"), this.blog.reactions.likes().get(0).at.toInstant(),
                "dated by the service's clock");
        assertTrue(this.blog.reactionService.getReactions(this.pools.getId(), this.blog.carl.getId()).isLiked());
    }

    @Test
    void testEveryMemberHasALikeOfTheirOwn() throws Exception {
        run(this.like, this.blog.carl, this.pools.getId());
        run(this.like, this.blog.boris, this.pools.getId());
        run(this.like, this.blog.anna, this.pools.getId());

        assertEquals(3, likes(this.pools));
    }

    @Test
    void testUnlikingTakesOnlyTheMembersOwnLikeBack() throws Exception {
        run(this.like, this.blog.carl, this.pools.getId());
        run(this.like, this.blog.boris, this.pools.getId());

        assertEquals(ActionResult.redirect("/post/pools#reactions"), run(this.unlike, this.blog.carl, this.pools.getId()));
        // unliking a post one does not like changes nothing either
        run(this.unlike, this.blog.carl, this.pools.getId());

        assertEquals(1, likes(this.pools));
        assertEquals(this.blog.boris.getId(), this.blog.reactions.likes().get(0).userId);
    }

    @Test
    void testADraftOrAScheduledPostCannotBeLikedNotEvenByItsAuthor() throws Exception {
        PostEntity draft = this.blog.draft("secret", this.blog.anna);
        PostEntity later = this.blog.scheduled("later", this.blog.anna);
        for (PostEntity post : new PostEntity[] { draft, later }) {
            for (SessionUser user : new SessionUser[] { this.blog.carl, this.blog.anna, this.blog.admin }) {
                FakeHttpServletResponse response = new FakeHttpServletResponse();
                assertEquals(NOT_FOUND, run(this.like, user, post.getId(), response), post.getSlug() + " " + user.getLogin());
                assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
            }
        }
        assertTrue(this.blog.reactions.likes().isEmpty());
    }

    @Test
    void testAPostThatBecameADraftCannotBeUnlikedByAnotherMember() throws Exception {
        run(this.like, this.blog.carl, this.pools.getId());
        this.pools.setPublished(false);

        // 404, so that the draft's existence is not revealed; the like stays, unseen
        assertEquals(NOT_FOUND, run(this.unlike, this.blog.carl, this.pools.getId()));
        assertEquals(1, this.blog.reactions.likes().size());
    }

    @Test
    void testAMissingOrMalformedPostIsNotFound() throws Exception {
        for (String id : new String[] { null, "", "abc", "0", "-3", "999" }) {
            assertEquals(NOT_FOUND, run(this.like, this.blog.carl, id), String.valueOf(id));
            assertEquals(NOT_FOUND, run(this.unlike, this.blog.carl, id), String.valueOf(id));
        }
        assertTrue(this.blog.reactions.likes().isEmpty());
    }
}
