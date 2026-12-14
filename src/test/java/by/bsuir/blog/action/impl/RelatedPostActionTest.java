package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.service.impl.TagServiceImpl;

class RelatedPostActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new RelatedPostAction(this.blog.postService, this.blog.categoryService,
            new TagServiceImpl(this.blog.tags, new FakeTransactions()), this.blog.sidebar);

    @Test
    void testACategoryListNamesItsCategoryForTheHeading() throws Exception {
        this.blog.post("pools", this.blog.anna);
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("category", "java");

        assertEquals(ActionResult.forward("/WEB-INF/pages/main.jsp"), this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy()));

        assertEquals("java", ((Category) request.attribute(RelatedPostAction.LIST_CATEGORY)).getSlug());
        assertNull(request.attribute(RelatedPostAction.LIST_TAG));
    }

    @Test
    void testATagListNamesItsTagForTheHeading() throws Exception {
        PostEntity post = this.blog.post("pools", this.blog.anna);
        long tagId = this.blog.tags.insert("Java");
        this.blog.tags.addPostTag(tagId, post.getId());
        FakeHttpServletRequest request = FakeHttpServletRequest.get().param("tag", "java");

        assertEquals(ActionResult.forward("/WEB-INF/pages/main.jsp"), this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy()));

        assertEquals("Java", request.attribute(RelatedPostAction.LIST_TAG), "the stored title, not the typed one");
        assertNull(request.attribute(RelatedPostAction.LIST_CATEGORY));
    }
}
