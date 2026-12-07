package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

class UpdatePostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new UpdatePostAction(this.blog.postService, this.blog.categoryService);
    private final PostEntity pools = this.blog.post("pools", this.blog.anna);
    private final PostEntity other = this.blog.post("other", this.blog.boris);
    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    private FakeHttpServletRequest form(SessionUser user, Object postId, String title, String type) {
        return ActionFixture.request("POST", user).param(Action.POST_ID, String.valueOf(postId))
                .param(Action.POST_TITLE, title).param(Action.POST_BODY, "New text")
                .param(Action.POST_CATEGORY, "life").param(Action.POST_TYPE, type).param(Action.POST_TAG, "jdbc");
    }

    private ActionResult send(FakeHttpServletRequest request) throws Exception {
        return this.action.execute(request.proxy(), this.response.proxy());
    }

    @Test
    void testAuthorChangesThePostInPlaceAndKeepsTheSlug() throws Exception {
        ActionResult view = send(form(this.blog.anna, this.pools.getId(), "Пулы, исправлено", "publish"));

        assertEquals(ActionResult.redirect("/post/pools"), view);
        PostEntity stored = this.blog.posts.find(this.pools.getId()).get();
        assertEquals("Пулы, исправлено", stored.getTitle());
        assertEquals("pools", stored.getSlug());
        assertEquals("New text", stored.getContent());
        assertEquals(this.blog.life.getId(), stored.getCategoryId());
        assertEquals(this.blog.anna.getId(), stored.getUserId());
        assertEquals(2, this.blog.posts.rows().size());
    }

    @Test
    void testTheAuthorChangesThePostsLanguage() throws Exception {
        assertEquals("en", this.pools.getLanguage());

        send(form(this.blog.anna, this.pools.getId(), "Пулы", "publish").param(Action.POST_LANGUAGE, "ru"));

        assertEquals("ru", this.blog.posts.find(this.pools.getId()).get().getLanguage());
    }

    @Test
    void testBackToDraftGoesToTheAuthorsList() throws Exception {
        assertEquals(ActionResult.redirect("/author/anna/posts"),
                send(form(this.blog.anna, this.pools.getId(), "Later", "draft")));
        assertFalse(this.blog.posts.find(this.pools.getId()).get().isPublished());
    }

    @Test
    void testAnotherMembersPostIsForbiddenEvenForAnAdmin() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"), send(form(this.blog.anna, this.other.getId(), "Mine now", "publish")));
        assertEquals(HttpServletResponse.SC_FORBIDDEN, this.response.status());
        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"), send(form(this.blog.admin, this.other.getId(), "Admin's", "publish")));
        assertEquals("Title of other", this.blog.posts.find(this.other.getId()).get().getTitle());
    }

    @Test
    void testUnknownOrMissingIdIsNotFound() throws Exception {
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), send(form(this.blog.anna, 999, "x", "publish")));
        assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), send(form(this.blog.anna, "", "x", "publish")));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
    }

    @Test
    void testTakenTitleShowsTheEditorStillEditingThePost() throws Exception {
        FakeHttpServletRequest request = form(this.blog.anna, this.pools.getId(), "TITLE OF OTHER", "publish");

        assertEquals(ActionResult.forward("/WEB-INF/pages/postWrite.jsp"), send(request));
        assertEquals("blog.titletaken", request.attribute("failure_message"));
        Post shown = (Post) request.attribute("post");
        assertEquals(this.pools.getId(), shown.getId());
        assertEquals("TITLE OF OTHER", shown.getTitle());
        assertEquals("Title of pools", this.blog.posts.find(this.pools.getId()).get().getTitle());
    }

}
