package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.entities.PostEntity;

class SendPostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new SendPostAction(this.blog.postService, this.blog.categoryService);

    private FakeHttpServletRequest form(String title, String category, String type, String tags) {
        return ActionFixture.request("POST", this.blog.anna).param(Action.POST_TITLE, title)
                .param(Action.POST_BODY, "Some text").param(Action.POST_CATEGORY, category)
                .param(Action.POST_TYPE, type).param(Action.POST_TAG, tags);
    }

    private String send(FakeHttpServletRequest request) throws Exception {
        return this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy());
    }

    @Test
    void testPublishedPostIsStoredByTheSessionUserAndShown() throws Exception {
        String view = send(form("  Пулы соединений ", "life", "publish", " java  jdbc "));

        PostEntity stored = this.blog.posts.getBySlug("puly-soedineniy").get();
        assertEquals("/blog/controller?action=postDetail&postSlug=puly-soedineniy", view);
        assertEquals("Пулы соединений", stored.getTitle());
        assertEquals(this.blog.anna.getId(), stored.getUserId());
        assertEquals(this.blog.life.getId(), stored.getCategoryId());
        assertTrue(stored.isPublished());
        assertEquals(2, this.blog.tags.getByPostId(stored.getId()).size());
    }

    @Test
    void testDraftGoesToTheAuthorsOwnList() throws Exception {
        String view = send(form("Not ready", "java", "draft", ""));

        assertEquals("/blog/controller?action=userPost&userLogin=anna", view);
        assertFalse(this.blog.posts.getBySlug("not-ready").get().isPublished());
    }

    @Test
    void testTakenTitleShowsTheEditorWithTheMessageAndTheTypedPost() throws Exception {
        this.blog.post("taken", this.blog.boris);
        FakeHttpServletRequest request = form("title OF taken", "life", "publish", "java jdbc");

        String view = send(request);

        assertEquals("/WEB-INF/pages/postWrite.jsp", view);
        assertEquals(true, request.attribute("write_failure"));
        assertEquals("blog.titletaken", request.attribute("failure_message"));
        Post typed = (Post) request.attribute("post");
        assertEquals("title OF taken", typed.getTitle());
        assertEquals("Some text", typed.getContent());
        assertEquals(this.blog.life.getId(), typed.getCategory().getId());
        assertTrue(typed.isPublished());
        assertEquals("java jdbc", request.attribute("postTags"));
        @SuppressWarnings("unchecked")
        List<Category> categories = (List<Category>) request.attribute("categories");
        assertEquals(2, categories.size());
        assertEquals(1, this.blog.posts.rows().size());
    }

    @Test
    void testInvalidPostShowsTheEditorWithTheGeneralMessage() throws Exception {
        for (FakeHttpServletRequest request : Arrays.asList(form("   ", "java", "publish", ""),
                form("Fine title", "no-such-category", "publish", ""), form("Fine title", null, "publish", ""))) {
            assertEquals("/WEB-INF/pages/postWrite.jsp", send(request));
            assertEquals("blog.postinvalid", request.attribute("failure_message"));
        }
        assertTrue(this.blog.posts.rows().isEmpty());
    }

}
