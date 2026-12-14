package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.view.Notice;
import by.bsuir.blog.controller.FakeHttpSession;

/** {@link ChangeRoleAction} on the users of {@link AdminFixture} */
class ChangeRoleActionTest {

    private final AdminFixture blog = new AdminFixture();
    private final ChangeRoleAction action = new ChangeRoleAction(this.blog.userService);

    private ActionResult run(FakeHttpServletRequest request, FakeHttpServletResponse response) throws Exception {
        return this.action.execute(request.proxy(), response.proxy());
    }

    private static Notice notice(FakeHttpServletRequest request) {
        return (Notice) request.session().attribute(Notice.ATTRIBUTE);
    }

    @Test
    void testAPromotionGoesBackToTheListPageWithANoticeAndReachesTheUsersSession() throws Exception {
        FakeHttpSession carlsSession = new FakeHttpSession().with(SessionUser.ATTRIBUTE,
                SessionUser.of(this.blog.userService.getAccount(this.blog.carl.getId()).get()));
        FakeHttpServletRequest request = this.blog.post(this.blog.root, "userId", "" + this.blog.carl.getId(),
                "role", "writer", "page", "2");

        assertEquals(ActionResult.redirect("/controller?action=adminUsers&page=2"), run(request, new FakeHttpServletResponse()));

        assertEquals(FakeUserRoleRepository.WRITER, this.blog.carl.getUserRoleId());
        assertEquals("blog.admin.rolechanged", notice(request).getKey());
        assertEquals("carl", notice(request).getArgs().get(0));
        // carl's next request
        new AccountCheck(this.blog.userService).check(FakeHttpServletRequest.get().session(carlsSession).proxy());
        assertTrue(((SessionUser) carlsSession.attribute(SessionUser.ATTRIBUTE)).isWriter());
    }

    @Test
    void testSelfDemotionIsRefusedWithItsNotice() throws Exception {
        FakeHttpServletRequest request = this.blog.post(this.blog.root, "userId", "" + this.blog.root.getId(),
                "role", "user");

        assertEquals(ActionResult.redirect("/controller?action=adminUsers"), run(request, new FakeHttpServletResponse()));

        assertEquals(FakeUserRoleRepository.ADMIN, this.blog.root.getUserRoleId());
        assertTrue(notice(request).isFailure());
        assertEquals("blog.admin.ownrole", notice(request).getKey());
    }

    @Test
    void testDemotingTheLastAdminIsRefusedWithItsNotice() throws Exception {
        run(this.blog.post(this.blog.root, "userId", "" + this.blog.second.getId(), "role", "writer"),
                new FakeHttpServletResponse());
        // a request of second's from before the demotion, which the controller would refuse today
        FakeHttpServletRequest request = this.blog.post(this.blog.second, "userId", "" + this.blog.root.getId(),
                "role", "writer");

        run(request, new FakeHttpServletResponse());

        assertEquals(FakeUserRoleRepository.ADMIN, this.blog.root.getUserRoleId());
        assertEquals("blog.admin.lastadmin", notice(request).getKey());
    }

    @Test
    void testAnUnknownUserOrRoleIsNotFound() throws Exception {
        for (FakeHttpServletRequest request : new FakeHttpServletRequest[] {
                this.blog.post(this.blog.root, "userId", "999", "role", "writer"),
                this.blog.post(this.blog.root, "userId", "x", "role", "writer"),
                this.blog.post(this.blog.root, "userId", "" + this.blog.carl.getId(), "role", "owner") }) {
            FakeHttpServletResponse response = new FakeHttpServletResponse();
            assertEquals(ActionResult.forward("/WEB-INF/pages/notFound.jsp"), run(request, response));
            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        }
        assertEquals(FakeUserRoleRepository.USER, this.blog.carl.getUserRoleId());
    }

}
