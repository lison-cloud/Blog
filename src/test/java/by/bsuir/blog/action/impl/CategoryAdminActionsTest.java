package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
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
        Notice notice = run(new CreateCategoryAction(this.blog.categoryService), post("titleEn", "Travel", "titleRu", "Путешествия"));

        assertFalse(notice.isFailure());
        assertEquals(Arrays.asList("Travel", "Путешествия", "travel"), notice.getArgs());
        FakeHttpServletRequest page = FakeHttpServletRequest.get().session(post().session());
        assertEquals(AdminCategoriesAction.VIEW, new AdminCategoriesAction(this.blog.categoryService)
                .execute(page.proxy(), new FakeHttpServletResponse().proxy()));
        @SuppressWarnings("unchecked")
        List<Category> categories = (List<Category>) page.attribute("categories");
        assertEquals(3, categories.size());
    }

    @Test
    void testATakenOrBlankTitleIsANotice() throws Exception {
        Notice taken = run(new CreateCategoryAction(this.blog.categoryService),
                post("titleEn", "java", "titleRu", "Новая"));
        assertEquals("blog.admin.categorytaken", taken.getKey());
        assertEquals(Arrays.asList("java"), taken.getArgs());
        assertEquals("blog.admin.categoryinvalid", run(new CreateCategoryAction(this.blog.categoryService),
                post("titleEn", " ", "titleRu", "Пусто")).getKey());
        assertEquals("blog.admin.categoryinvalid", run(new CreateCategoryAction(this.blog.categoryService),
                post("titleEn", "Only English")).getKey());
        Notice renamed = run(new RenameCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.life.getId(), "titleEn", "Life", "titleRu", this.blog.java.getTitleRu()));
        assertEquals("blog.admin.categorytaken", renamed.getKey());
        assertEquals(Arrays.asList(this.blog.java.getTitleRu()), renamed.getArgs());
        assertEquals(2, this.blog.categories.rows().size());
    }

    @Test
    void testRenameChangesEitherTitle() throws Exception {
        Notice notice = run(new RenameCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.life.getId(), "titleEn", "Life", "titleRu", "Жизнь"));

        assertEquals("blog.admin.categoryrenamed", notice.getKey());
        assertEquals("Life", this.blog.life.getTitleEn());
        assertEquals("Жизнь", this.blog.life.getTitleRu());
        assertEquals("life", this.blog.life.getSlug());

        run(new RenameCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.life.getId(), "titleEn", "Living", "titleRu", "Жизнь"));
        assertEquals("Living", this.blog.life.getTitleEn());
        assertEquals("Жизнь", this.blog.life.getTitleRu());
    }

    @Test
    void testDeleteRefusesACategoryInUseAndDeletesAnUnusedOne() throws Exception {
        Notice refused = run(new DeleteCategoryAction(this.blog.categoryService),
                post("id", "" + this.blog.java.getId()));
        assertTrue(refused.isFailure());
        assertEquals("blog.admin.categoryinuse", refused.getKey());
        assertEquals(Arrays.asList("Java", this.blog.java.getTitleRu()), refused.getArgs());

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
            action.execute(post("id", "999", "titleEn", "X", "titleRu", "Икс").proxy(), response.proxy());
            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        }
    }

}
