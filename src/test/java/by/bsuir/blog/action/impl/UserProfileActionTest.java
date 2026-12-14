package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

/** The Profile tab and the member's own page: the user and the counts the viewer may see */
class UserProfileActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action profile = new UserProfileAction(this.blog.userService(), this.blog.postService);
    private final Action home = new UserHomeAction(this.blog.userService(), this.blog.postService);
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    UserProfileActionTest() {
        PostEntity published = this.blog.post("published", this.blog.anna);
        PostEntity draft = this.blog.draft("secret", this.blog.anna);
        this.blog.scheduled("later", this.blog.anna);
        this.blog.comment(published, this.blog.anna, "on her post");
        this.blog.comment(draft, this.blog.anna, "on her draft");
    }

    private AuthorCounts counts(Action action, FakeHttpServletRequest request, String view) throws Exception {
        assertEquals(ActionResult.forward(view), action.execute(request.proxy(), this.response.proxy()));
        assertEquals("anna", ((User) request.attribute("user")).getLogin());
        return (AuthorCounts) request.attribute(UserProfileAction.AUTHOR_COUNTS);
    }

    private AuthorCounts profileOf(SessionUser viewer) throws Exception {
        FakeHttpServletRequest request = viewer == null ? FakeHttpServletRequest.get()
                : ActionFixture.request("GET", viewer);
        return counts(this.profile, request.param(Action.USER_LOGIN, "anna"), "/WEB-INF/pages/userProfile.jsp");
    }

    @Test
    void testOtherReadersCountOnlyWhatThePublicSees() throws Exception {
        for (SessionUser viewer : new SessionUser[] { null, this.blog.boris, this.blog.carl }) {
            AuthorCounts counts = profileOf(viewer);
            assertEquals(1, counts.getPosts(), String.valueOf(viewer));
            assertEquals(1, counts.getComments(), String.valueOf(viewer));
        }
    }

    @Test
    void testTheAuthorCountsTheirDraftsAndScheduledPosts() throws Exception {
        AuthorCounts counts = profileOf(this.blog.anna);
        assertEquals(3, counts.getPosts());
        assertEquals(2, counts.getComments());

        AuthorCounts home = counts(this.home, ActionFixture.request("GET", this.blog.anna), "/WEB-INF/pages/userHome.jsp");
        assertEquals(3, home.getPosts());
    }

    @Test
    void testAnAdminCountsTheCommentsOnEveryPostAndThePostsOfThePostsTab() throws Exception {
        AuthorCounts counts = profileOf(this.blog.admin);
        assertEquals(1, counts.getPosts());
        assertEquals(2, counts.getComments());
    }

    @Test
    void testAnUnknownUserIsNotFound() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param(Action.USER_LOGIN, "nobody");
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"),
                this.profile.execute(request.proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
        assertNull(request.attribute(UserProfileAction.AUTHOR_COUNTS));
    }
}
