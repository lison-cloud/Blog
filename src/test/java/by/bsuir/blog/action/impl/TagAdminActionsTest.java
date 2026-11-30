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
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.impl.TagServiceImpl;
import by.bsuir.blog.view.Notice;

/**
 * The admin's tag actions ({@link AdminTagsAction}, {@link RenameTagAction}, {@link DeleteTagAction},
 * {@link MergeTagAction}) with the real tag service on {@link ActionFixture}'s tags: java on a post and a
 * draft, jvm on the post
 */
class TagAdminActionsTest {

    private final ActionFixture blog = new ActionFixture();
    private final TagService tagService = new TagServiceImpl(this.blog.tags, new FakeTransactions());
    private final long java;
    private final long jvm;
    private final long post;

    TagAdminActionsTest() throws Exception {
        this.post = this.blog.post("pools", this.blog.anna).getId();
        long draft = this.blog.draft("secret", this.blog.anna).getId();
        this.java = this.blog.tags.insert("java");
        this.jvm = this.blog.tags.insert("jvm");
        this.blog.tags.addPostTag(this.java, this.post);
        this.blog.tags.addPostTag(this.java, draft);
        this.blog.tags.addPostTag(this.jvm, this.post);
    }

    private FakeHttpServletRequest post(String... params) {
        FakeHttpServletRequest request = ActionFixture.request("POST", this.blog.admin);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return request;
    }

    private static Notice run(Action action, FakeHttpServletRequest request) throws Exception {
        assertEquals(AdminTagsAction.PAGE, action.execute(request.proxy(), new FakeHttpServletResponse().proxy()));
        return (Notice) request.session().attribute(Notice.ATTRIBUTE);
    }

    @Test
    void testThePageCountsEveryPostDraftsIncluded() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        assertEquals(AdminTagsAction.VIEW, new AdminTagsAction(this.tagService).execute(request.proxy(),
                new FakeHttpServletResponse().proxy()));

        @SuppressWarnings("unchecked")
        List<TagCount> tags = (List<TagCount>) request.attribute("tags");
        assertEquals("java", tags.get(0).getTitle());
        assertEquals(2, tags.get(0).getPosts());
    }

    @Test
    void testRenameAndATakenTitle() throws Exception {
        assertEquals("blog.admin.tagrenamed",
                run(new RenameTagAction(this.tagService), post("id", "" + this.java, "title", "Java")).getKey());
        assertEquals("Java", this.blog.tags.find(this.java).get().getTitle());
        assertEquals("blog.admin.tagtaken",
                run(new RenameTagAction(this.tagService), post("id", "" + this.java, "title", "JVM")).getKey());
    }

    @Test
    void testDeleteRemovesTheTagAndItsLinksButNotThePosts() throws Exception {
        Notice notice = run(new DeleteTagAction(this.tagService), post("id", "" + this.jvm));

        assertEquals("blog.admin.tagdeleted", notice.getKey());
        assertFalse(this.blog.tags.find(this.jvm).isPresent());
        assertFalse(this.blog.tags.isLinked(this.jvm, this.post));
        assertTrue(this.blog.posts.find(this.post).isPresent());
    }

    @Test
    void testMergeAndMergingATagIntoItself() throws Exception {
        Notice merged = run(new MergeTagAction(this.tagService), post("id", "" + this.jvm, "into", "" + this.java));
        assertEquals("blog.admin.tagmerged", merged.getKey());
        assertFalse(this.blog.tags.find(this.jvm).isPresent());
        assertTrue(this.blog.tags.isLinked(this.java, this.post));

        Notice self = run(new MergeTagAction(this.tagService), post("id", "" + this.java, "into", "" + this.java));
        assertEquals("blog.admin.mergeself", self.getKey());
    }

    @Test
    void testAnUnknownTagIsNotFound() throws Exception {
        for (Action action : new Action[] { new RenameTagAction(this.tagService), new DeleteTagAction(this.tagService),
                new MergeTagAction(this.tagService) }) {
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            action.execute(post("id", "999", "into", "" + this.java, "title", "x").proxy(), response.proxy());
            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        }
    }

}
