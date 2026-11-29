package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.view.Notice;

/**
 * The admin's category actions ({@link AdminCategoriesAction}, {@link CreateCategoryAction},
 * {@link RenameCategoryAction}, {@link DeleteCategoryAction}) on {@link ActionFixture}: categories
 * java (with posts) and life
 */
class CategoryAdminActionsTest {

    private final ActionFixture blog = new ActionFixture();

    CategoryAdminActionsTest() {
        this.blog.post("pools", this.blog.anna);
    }

    private FakeHttpServletRequest post(String... params) {
        FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.admin);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return request;
    }

    private static Notice run(Action action, FakeHttpServletRequest request) throws Exception {
        assertEquals(AdminCategoriesAction.PAGE, action.execute(request.proxy(), new FakeHttpServletResponse().proxy()));
        return (Notice) request.session().attribute(Notice.ATTRIBUTE);
    }

    @Test
    void testCreateAddsACategoryThatTheNextPageLists() throws Exception {
        Notice notice = run(new CreateCategoryAction(this.blog.categoryService), post("title", "Путешествия"));

        assertFalse(notice.isFailure());
        assertEquals("puteshestviya", notice.getArgs().get(1));
        FakeHttpServletRequest page = FakeHttpServletRequest.get().session(post().session());
        assertEquals(AdminCategoriesAction.VIEW, new AdminCategoriesAction(this.blog.categoryService)
                .execute(page.proxy(), new FakeHttpServletResponse().proxy()));
        @SuppressWarnings("unchecked")
        List<Category> categories = (List<Category>) page.attribute("categories");
        assertEquals(3, categories.size());
    }

    @Test
    void testATakenOrBlankTitleIsANotice() throws Exception {
        assertEquals("blog.admin.categorytaken",
                run(new CreateCategoryAction(this.blog.categoryService), post("title", "java")).getKey());
        assertEquals("blog.admin.categoryinvalid",
                run(new CreateCategoryAction(this.blog.categoryService), post("title", " ")).getKey());
        assertEquals("blog.admin.categorytaken", run(new RenameCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.life.getId(), "title", "JAVA")).getKey());
        assertEquals(2, this.blog.categories.rows().size());
    }

    @Test
    void testRenameChangesTheTitle() throws Exception {
        Notice notice = run(new RenameCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.life.getId(), "title", "Жизнь"));

        assertEquals("blog.admin.categoryrenamed", notice.getKey());
        assertEquals("Жизнь", this.blog.life.getTitle());
        assertEquals("life", this.blog.life.getSlug());
    }

    @Test
    void testDeleteRefusesACategoryInUseAndDeletesAnUnusedOne() throws Exception {
        Notice refused = run(new DeleteCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.java.getId()));
        assertTrue(refused.isFailure());
        assertEquals("blog.admin.categoryinuse", refused.getKey());
        assertEquals("Java", refused.getArgs().get(0));

        Notice deleted = run(new DeleteCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.life.getId()));
        assertEquals("blog.admin.categorydeleted", deleted.getKey());
        assertEquals(1, this.blog.categories.rows().size());
    }

    @Test
    void testAnUnknownCategoryIsNotFound() throws Exception {
        for (Action action : new Action[] { new RenameCategoryAction(this.blog.categoryService),
                new DeleteCategoryAction(this.blog.categoryService) }) {
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            action.execute(post("id", "999", "title", "X").proxy(), response.proxy());
            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        }
    }

}
