package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import by.bsuir.blog.CompositionRoot;
import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.repository.IntegrationDatabase;
import by.bsuir.blog.security.SessionUser;

/**
 * Moderation on MySQL, through the application as CompositionRoot builds it: an admin deletes a
 * seeded post that has comments and tags by another member, and a writer cannot.
 */
class DeletePostActionIT {

    /** Seeded post 3, "Windows and Linux (Fedora KDE)" by fushiguro, with a comment by Andrey2008 and tags */
    private static final long POST_ID = 3;

    private IntegrationDatabase db;
    private Action deletePost;
    private Action deleteComment;

    @BeforeEach
    void setUp() throws Exception {
        this.db = IntegrationDatabase.fresh();
        this.deletePost = action("deletePost");
        this.deleteComment = action("deleteComment");
    }

    @AfterEach
    void tearDown() throws Exception {
        this.db.close();
    }

    private Action action(String name) {
        HttpServletRequest request = FakeHttpServletRequest.get().param("action", name).proxy();
        return CompositionRoot.buildActionFactory(this.db.pool()).getAction(request).get().getAction();
    }

    private long count(String sql) throws Exception {
        return this.db.count(sql, POST_ID);
    }

    @Test
    void testAdminDeletesAnotherMembersCommentedPostWithItsCommentsAndTagLinks() throws Exception {
        long tags = this.db.count("SELECT COUNT(*) FROM blog.tag");
        assertEquals(1, count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_p_id = ?"));

        ActionResult view = this.deletePost.execute(ActionFixture.request("POST", new SessionUser(1, "admin", "admin"))
                .param(Action.POST_ID, String.valueOf(POST_ID)).proxy(), new FakeHttpServletResponse().proxy());

        assertEquals(ActionResult.home(), view);
        assertEquals(0, count("SELECT COUNT(*) FROM blog.post WHERE p_id = ?"));
        assertEquals(0, count("SELECT COUNT(*) FROM blog.post_comment WHERE pc_p_id = ?"));
        assertEquals(0, count("SELECT COUNT(*) FROM blog.post_tag WHERE pt_p_id = ?"));
        assertEquals(tags, this.db.count("SELECT COUNT(*) FROM blog.tag"));
        assertEquals(3, this.db.count("SELECT COUNT(*) FROM blog.post"));
    }

    @Test
    void testWriterCannotDeleteAnotherWritersPost() throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        ActionResult view = this.deletePost.execute(ActionFixture.request("POST", new SessionUser(2, "writer", "writer"))
                .param(Action.POST_ID, String.valueOf(POST_ID)).proxy(), response.proxy());

        assertEquals(ActionResult.forward("/WEB-INF/pages/forbidden.jsp"), view);
        assertEquals(403, response.status());
        assertEquals(1, count("SELECT COUNT(*) FROM blog.post WHERE p_id = ?"));
    }

    @Test
    void testAdminDeletesAnotherMembersComment() throws Exception {
        long comments = this.db.count("SELECT COUNT(*) FROM blog.post_comment");
        long commentId = this.db.count("SELECT MIN(pc_id) FROM blog.post_comment WHERE pc_u_login <> 'admin'");

        this.deleteComment.execute(ActionFixture.request("POST", new SessionUser(1, "admin", "admin"))
                .param(Action.COMMENT_ID, String.valueOf(commentId)).proxy(), new FakeHttpServletResponse().proxy());

        assertEquals(comments - 1, this.db.count("SELECT COUNT(*) FROM blog.post_comment"));
    }

}
