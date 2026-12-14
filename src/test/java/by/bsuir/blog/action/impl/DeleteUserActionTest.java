package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.view.Notice;

/** {@link DeleteUserAction} on the users of {@link AdminFixture} */
class DeleteUserActionTest {

    private final AdminFixture blog = new AdminFixture();
    private final DeleteUserAction action = new DeleteUserAction(this.blog.userService);

    private Notice run(FakeHttpServletRequest request) throws Exception {
        assertEquals(ActionResult.redirect("/controller?action=adminUsers"), this.action.execute(request.proxy(),
                new FakeHttpServletResponse().proxy()));
        return (Notice) request.session().attribute(Notice.ATTRIBUTE);
    }

    private boolean exists(long id) throws Exception {
        return this.blog.users.find(id).isPresent();
    }

    @Test
    void testAUserWithoutContentIsDeleted() throws Exception {
        Notice notice = run(this.blog.post(this.blog.root, "userId", "" + this.blog.carl.getId()));

        assertFalse(exists(this.blog.carl.getId()));
        assertFalse(notice.isFailure());
        assertEquals("blog.admin.userdeleted", notice.getKey());
        assertEquals("carl", notice.getArgs().get(0));
    }

    @Test
    void testAUserWithCommentsIsRefusedWithAHint() throws Exception {
        PostCommentEntity comment = new PostCommentEntity();
        comment.setUserId(this.blog.carl.getId());
        comment.setText("hi");
        this.blog.comments.insert(comment);

        Notice notice = run(this.blog.post(this.blog.root, "userId", "" + this.blog.carl.getId()));

        assertTrue(exists(this.blog.carl.getId()));
        assertTrue(notice.isFailure());
        assertEquals("blog.admin.hascontent", notice.getKey());
    }

    @Test
    void testAnAdminCannotDeleteThemselves() throws Exception {
        Notice notice = run(this.blog.post(this.blog.root, "userId", "" + this.blog.root.getId()));

        assertTrue(exists(this.blog.root.getId()));
        assertEquals("blog.admin.ownaccount", notice.getKey());
    }

    @Test
    void testAnUnknownUserIsNotFound() throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        this.action.execute(this.blog.post(this.blog.root, "userId", "999").proxy(), response.proxy());

        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        assertEquals(4, this.blog.users.rows().size());
    }

}
