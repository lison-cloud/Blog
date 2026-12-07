package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;

class SendPostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new SendPostAction(this.blog.postService, this.blog.categoryService);

    private FakeHttpServletRequest form(String title, String category, String type, String tags) {
        return ActionFixture.request("POST", this.blog.anna).param(Action.POST_TITLE, title)
                .param(Action.POST_BODY, "Some text").param(Action.POST_CATEGORY, category)
                .param(Action.POST_TYPE, type).param(Action.POST_TAG, tags);
    }

    private ActionResult send(FakeHttpServletRequest request) throws Exception {
        return this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy());
    }

    @Test
    void testPublishedPostIsStoredByTheSessionUserAndShown() throws Exception {
        ActionResult view = send(form("  Пулы соединений ", "life", "publish", " java  jdbc "));

        PostEntity stored = this.blog.posts.getBySlug("puly-soedineniy").get();
        assertEquals(ActionResult.redirect("/post/puly-soedineniy"), view);
        assertEquals("Пулы соединений", stored.getTitle());
        assertEquals(this.blog.anna.getId(), stored.getUserId());
        assertEquals(this.blog.life.getId(), stored.getCategoryId());
        assertTrue(stored.isPublished());
        assertEquals(2, this.blog.tags.getByPostId(stored.getId()).size());
    }

    @Test
    void testThePostIsStoredInTheLanguageChosenInTheEditor() throws Exception {
        send(form("Russian from English", "java", "publish", "").param(Action.POST_LANGUAGE, "ru"));

        assertEquals("ru", this.blog.posts.getBySlug("russian-from-english").get().getLanguage());
    }

    @Test
    void testWithoutAChoiceThePostIsInTheInterfaceLanguage() throws Exception {
        FakeHttpServletRequest russian = form("Without choice", "java", "publish", "");
        russian.session().with(SessionUser.LANGUAGE_ATTRIBUTE, "ru");
        send(russian);
        send(form("English default", "java", "publish", ""));

        assertEquals("ru", this.blog.posts.getBySlug("without-choice").get().getLanguage());
        assertEquals("en", this.blog.posts.getBySlug("english-default").get().getLanguage());
    }

    @Test
    void testAnUnknownLanguageShowsTheEditorWithTheGeneralMessage() throws Exception {
        FakeHttpServletRequest request = form("German", "java", "publish", "").param(Action.POST_LANGUAGE, "de");

        assertEquals(ActionResult.forward("/WEB-INF/pages/postWrite.jsp"), send(request));
        assertEquals("blog.postinvalid", request.attribute("failure_message"));
        assertTrue(this.blog.posts.rows().isEmpty());
    }

    @Test
    void testDraftGoesToTheAuthorsOwnList() throws Exception {
        ActionResult view = send(form("Not ready", "java", "draft", ""));

        assertEquals(ActionResult.redirect("/author/anna/posts"), view);
        assertFalse(this.blog.posts.getBySlug("not-ready").get().isPublished());
    }

    @Test
    void testTakenTitleShowsTheEditorWithTheMessageAndTheTypedPost() throws Exception {
        this.blog.post("taken", this.blog.boris);
        FakeHttpServletRequest request = form("title OF taken", "life", "publish", "java jdbc");

        ActionResult view = send(request);

        assertEquals(ActionResult.forward("/WEB-INF/pages/postWrite.jsp"), view);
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
            assertEquals(ActionResult.forward("/WEB-INF/pages/postWrite.jsp"), send(request));
            assertEquals("blog.postinvalid", request.attribute("failure_message"));
        }
        assertTrue(this.blog.posts.rows().isEmpty());
    }

    @Test
    void testAPublicationDateInUtcSchedulesThePost() throws Exception {
        ActionResult view = send(form("Queued", "java", "publish", "").param(Action.POST_PUBLISHED_AT, "2026-08-01T09:30"));

        PostEntity stored = this.blog.posts.getBySlug("queued").get();
        assertEquals(ActionResult.redirect("/post/queued"), view);
        assertEquals(java.time.Instant.parse("2026-08-01T09:30:00Z"), stored.getPublishedAt().toInstant());
        assertTrue(this.blog.postService.getBySlug("queued").get().isScheduled());
    }

    @Test
    void testAnUnreadableDateShowsTheEditorAndStoresNothing() throws Exception {
        FakeHttpServletRequest request = form("Queued", "java", "publish", "").param(Action.POST_PUBLISHED_AT,
                "next friday");

        assertEquals(PostEditor.VIEW, send(request));

        assertEquals("blog.baddate", request.attribute("failure_message"));
        assertFalse(this.blog.posts.getBySlug("queued").isPresent());
    }

    @Test
    void testTheDateFieldReadsUtcDateTimes() {
        assertEquals(java.time.Instant.parse("2026-12-01T09:30:00Z"),
                PostEditor.publishedAt("2026-12-01T09:30").get().toInstant());
        assertEquals(java.time.Instant.parse("2026-12-01T09:30:15Z"),
                PostEditor.publishedAt(" 2026-12-01 09:30:15 ").get().toInstant());
        assertFalse(PostEditor.publishedAt("").isPresent());
        assertFalse(PostEditor.publishedAt(null).isPresent());
        assertFalse(PostEditor.publishedAt("2026-13-01T09:30").isPresent());
        assertFalse(PostEditor.publishedAt("01.12.2026 09:30").isPresent());
    }
}
