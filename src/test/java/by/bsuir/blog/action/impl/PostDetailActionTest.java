package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.security.SessionUser;

class PostDetailActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new PostDetailAction(this.blog.postService, this.blog.reactionService, this.blog.sidebar);

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    PostDetailActionTest() {
        this.blog.post("pools", this.blog.anna);
        this.blog.draft("secret", this.blog.anna);
        this.blog.scheduled("later", this.blog.anna);
    }

    private static FakeHttpServletRequest show(String slug, SessionUser user) {
        FakeHttpServletRequest request = user == null
                ? FakeHttpServletRequest.get().session(new FakeHttpSession())
                : ActionFixture.request("GET", user);
        return request.param(Action.SLUG_PARAM, slug);
    }

    private void assertShown(String slug, SessionUser user) throws Exception {
        FakeHttpServletRequest request = show(slug, user);
        assertEquals(ActionResult.forward("/WEB-INF/pages/postDetail.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals(slug, ((Post) request.attribute("post")).getSlug());
    }

    private void assertNotFound(String slug, SessionUser user) throws Exception {
        FakeHttpServletRequest request = show(slug, user);
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertNull(request.attribute("post"));
    }

    @Test
    void testPublishedPostIsShownToAnyone() throws Exception {
        assertShown("pools", null);
        assertShown("pools", this.blog.carl);
    }

    @Test
    void testDraftIsShownToItsAuthor() throws Exception {
        assertShown("secret", this.blog.anna);
    }

    @Test
    void testDraftIsShownToAnAdmin() throws Exception {
        assertShown("secret", this.blog.admin);
    }

    @Test
    void testDraftIsNotFoundForAnonymousReaders() throws Exception {
        assertNotFound("secret", null);
    }

    @Test
    void testDraftIsNotFoundForOtherMembers() throws Exception {
        assertNotFound("secret", this.blog.boris);
    }

    @Test
    void testDraftIsNotFoundForAUser() throws Exception {
        assertNotFound("secret", this.blog.carl);
    }

    @Test
    void testUnknownSlugIsNotFound() throws Exception {
        assertNotFound("no-such-post", this.blog.anna);
    }

    @Test
    void testScheduledPostIsShownToItsAuthorAndAdminsAsScheduled() throws Exception {
        assertShown("later", this.blog.anna);
        assertShown("later", this.blog.admin);
        FakeHttpServletRequest request = show("later", this.blog.anna);
        this.action.execute(request.proxy(), this.response.proxy());
        assertTrue(((Post) request.attribute("post")).isScheduled());
    }

    @Test
    void testScheduledPostIsNotFoundForEveryoneElseUntilItsDate() throws Exception {
        assertNotFound("later", null);
        assertNotFound("later", this.blog.boris);
        assertNotFound("later", this.blog.carl);
    }

    @SuppressWarnings("unchecked")
    @Test
    void testThePostComesWithTheRelatedPostsThePublicSees() throws Exception {
        // all in java: pools is published, secret a draft, later scheduled
        this.blog.post("threads", this.blog.boris);
        FakeHttpServletRequest request = show("pools", this.blog.anna);

        this.action.execute(request.proxy(), this.response.proxy());

        List<Post> related = (List<Post>) request.attribute(PostDetailAction.RELATED_POSTS);
        assertEquals(Arrays.asList("threads"), related.stream().map(Post::getSlug).collect(Collectors.toList()));
    }


    @Test
    void testThePostHasItsLikesAndWhetherTheViewerLikesIt() throws Exception {
        long pools = this.blog.posts.getBySlug("pools").get().getId();
        this.blog.reactionService.like(pools, this.blog.carl.getId());
        this.blog.reactionService.like(pools, this.blog.boris.getId());

        FakeHttpServletRequest anonymous = show("pools", null);
        FakeHttpServletRequest carl = show("pools", this.blog.carl);
        FakeHttpServletRequest anna = show("pools", this.blog.anna);
        for (FakeHttpServletRequest request : Arrays.asList(anonymous, carl, anna)) {
            this.action.execute(request.proxy(), this.response.proxy());
        }

        Reactions seen = (Reactions) anonymous.attribute("reactions");
        assertEquals(2, seen.getLikes());
        assertFalse(seen.isLiked(), "an anonymous reader likes nothing");
        assertTrue(((Reactions) carl.attribute("reactions")).isLiked());
        assertFalse(((Reactions) anna.attribute("reactions")).isLiked());
    }
}
