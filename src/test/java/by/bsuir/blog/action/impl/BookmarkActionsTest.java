package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

/**
 * Saving posts for later and the private list of saved posts (S14); that only members may, saving
 * by POST with the token, is CompositionRootTest's
 */
class BookmarkActionsTest {

    private static final ActionResult NOT_FOUND = ActionResult.forward("/WEB-INF/pages/notFound.jsp");

    private final ActionFixture blog = new ActionFixture();
    private final Action save = new SavePostAction(this.blog.postService, this.blog.reactionService, true);
    private final Action unsave = new SavePostAction(this.blog.postService, this.blog.reactionService, false);
    private final Action saved = new SavedPostsAction(this.blog.postService);
    private final PostEntity pools = this.blog.post("pools", this.blog.anna);
    private final PostEntity threads = this.blog.post("threads", this.blog.boris);

    private ActionResult run(Action action, SessionUser user, PostEntity post) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("POST", user).param(Action.POST_ID,
                String.valueOf(post.getId()));
        return action.execute(request.proxy(), new FakeHttpServletResponse().proxy());
    }

    /** The slugs of the member's saved list, page 1, in the language given (null: all) */
    @SuppressWarnings("unchecked")
    private List<String> savedBy(SessionUser user, String language) throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("GET", user);
        if (language != null) {
            request.param(Action.LANGUAGE_FILTER, language);
        }
        FakeHttpServletResponse response = new FakeHttpServletResponse();
        assertEquals(SavedPostsAction.VIEW, this.saved.execute(request.proxy(), response.proxy()));
        assertEquals("private, no-store", response.header("Cache-Control"));
        return ((List<Post>) request.attribute("posts")).stream().map(Post::getSlug).collect(Collectors.toList());
    }

    @Test
    void testAMemberSavesAPostOnceAndGoesBackToItsButtons() throws Exception {
        assertEquals(ActionResult.redirect("/post/pools#reactions"), run(this.save, this.blog.carl, this.pools));
        run(this.save, this.blog.carl, this.pools);

        assertEquals(1, this.blog.reactions.bookmarks().size());
        assertTrue(this.blog.reactionService.getReactions(this.pools.getId(), this.blog.carl.getId()).isSaved());
        assertEquals(Arrays.asList("pools"), savedBy(this.blog.carl, null));
    }

    @Test
    void testTheListIsTheMembersOwnNewestSavedFirst() throws Exception {
        this.blog.reactionService.save(this.threads.getId(), this.blog.carl.getId());
        // saved later, though published at the same time
        this.blog.reactions.addBookmark(this.pools.getId(), this.blog.carl.getId(), Timestamp.valueOf("2026-07-01 00:00:00"));
        this.blog.reactionService.save(this.threads.getId(), this.blog.boris.getId());

        assertEquals(Arrays.asList("pools", "threads"), savedBy(this.blog.carl, null));
        assertEquals(Arrays.asList("threads"), savedBy(this.blog.boris, null));
        // nobody sees another member's bookmarks: anna has saved nothing
        assertEquals(Arrays.asList(), savedBy(this.blog.anna, null));
    }

    @Test
    void testUnsavingRemovesThePostFromTheList() throws Exception {
        run(this.save, this.blog.carl, this.pools);
        run(this.save, this.blog.carl, this.threads);

        assertEquals(ActionResult.redirect("/post/pools#reactions"), run(this.unsave, this.blog.carl, this.pools));
        run(this.unsave, this.blog.carl, this.pools);

        assertEquals(Arrays.asList("threads"), savedBy(this.blog.carl, null));
    }

    @Test
    void testAPostThatBecameADraftLeavesTheListUntilItIsPublishedAgain() throws Exception {
        run(this.save, this.blog.carl, this.pools);
        run(this.save, this.blog.carl, this.threads);
        run(this.save, this.blog.anna, this.pools);

        this.pools.setPublished(false);
        assertEquals(Arrays.asList("threads"), savedBy(this.blog.carl, null));
        // its author still sees their own draft
        assertEquals(Arrays.asList("pools"), savedBy(this.blog.anna, null));
        this.pools.setPublished(true);
        assertEquals(2, savedBy(this.blog.carl, null).size());
    }

    @Test
    void testADeletedPostLeavesTheList() throws Exception {
        run(this.save, this.blog.carl, this.pools);
        run(this.save, this.blog.carl, this.threads);

        this.blog.postService.delete(this.pools.getId());

        assertEquals(Arrays.asList("threads"), savedBy(this.blog.carl, null));
        assertEquals(1, this.blog.reactions.bookmarks().size());
    }

    @Test
    void testTheListCanBeLimitedToOneLanguage() throws Exception {
        this.threads.setLanguage("ru");
        run(this.save, this.blog.carl, this.pools);
        run(this.save, this.blog.carl, this.threads);

        assertEquals(Arrays.asList("threads"), savedBy(this.blog.carl, "ru"));
        assertEquals(Arrays.asList("pools"), savedBy(this.blog.carl, "en"));
    }

    @Test
    void testADraftOrAScheduledPostCannotBeSaved() throws Exception {
        PostEntity draft = this.blog.draft("secret", this.blog.anna);
        PostEntity later = this.blog.scheduled("later", this.blog.anna);

        for (SessionUser user : new SessionUser[] { this.blog.carl, this.blog.anna, this.blog.admin }) {
            assertEquals(NOT_FOUND, run(this.save, user, draft));
            assertEquals(NOT_FOUND, run(this.save, user, later));
        }
        assertTrue(this.blog.reactions.bookmarks().isEmpty());
    }

    @Test
    void testAPageAfterTheLastIsNotFound() throws Exception {
        FakeHttpServletRequest request = ActionFixture.request("GET", this.blog.carl).param(Action.PAGE_PARAM, "2");
        assertEquals(NOT_FOUND, this.saved.execute(request.proxy(), new FakeHttpServletResponse().proxy()));
    }
}
