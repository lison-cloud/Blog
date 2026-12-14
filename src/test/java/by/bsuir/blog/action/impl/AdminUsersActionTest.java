package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.view.Notice;

/** {@link AdminUsersAction} on the users of {@link AdminFixture} */
class AdminUsersActionTest {

    private final AdminFixture admin = new AdminFixture();

    @Test
    void testShowsAPageOfUsersAndTheNoticeOfTheLastAction() throws Exception {
        FakeHttpSession session = new FakeHttpSession();
        Notice.flash(FakeHttpServletRequest.get().session(session).proxy(), Notice.success("blog.admin.rolechanged", "carl"));
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(session);

        ActionResult view = new AdminUsersAction(this.admin.userService).execute(request.proxy(),
                new FakeHttpServletResponse().proxy());

        assertEquals(AdminUsersAction.VIEW, view);
        @SuppressWarnings("unchecked")
        List<UserSummary> users = (List<UserSummary>) request.attribute("users");
        assertEquals(4, users.size());
        assertEquals(4, ((Page<?>) request.attribute("listPage")).getTotal());
        assertEquals("blog.admin.rolechanged", ((Notice) request.attribute(Notice.ATTRIBUTE)).getKey());
        assertNull(session.attribute(Notice.ATTRIBUTE));
    }

    @Test
    void testAPagePastTheLastIsNotFound() throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        new AdminUsersAction(this.admin.userService).execute(FakeHttpServletRequest.get().param("page", "2").proxy(),
                response.proxy());

        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
    }

}
