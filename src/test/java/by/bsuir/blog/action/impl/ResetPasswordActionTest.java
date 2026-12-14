package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;

import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.security.AccountCheck;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.util.PasswordGenerator;
import by.bsuir.blog.view.Notice;

/** {@link ResetPasswordAction} on the users of {@link AdminFixture} */
class ResetPasswordActionTest {

    private final AdminFixture blog = new AdminFixture();
    private final ResetPasswordAction action = new ResetPasswordAction(this.blog.userService,
            new PasswordGenerator(new SecureRandom()));

    @Test
    void testShowsATemporaryPasswordOnceThatLogsTheUserInAndEndsTheirSessions() throws Exception {
        FakeHttpSession carlsSession = new FakeHttpSession().with(SessionUser.ATTRIBUTE,
                SessionUser.of(this.blog.userService.getAccount(this.blog.carl.getId()).get()));
        FakeHttpServletRequest request = this.blog.post(this.blog.root, "userId", "" + this.blog.carl.getId(),
                "page", "3");
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        assertEquals(ResetPasswordAction.VIEW, this.action.execute(request.proxy(), response.proxy()));

        String temporary = (String) request.attribute("temporaryPassword");
        assertEquals(PasswordGenerator.LENGTH, temporary.length());
        assertEquals("carl", request.attribute("resetLogin"));
        assertEquals(3, request.attribute("backPage"));
        assertEquals("no-store", response.header("Cache-Control"));
        assertNull(request.session().attribute(Notice.ATTRIBUTE), "the password is not kept in the session");
        assertTrue(this.blog.userService.authenticate("carl@example.com", temporary).isPresent());
        new AccountCheck(this.blog.userService).check(FakeHttpServletRequest.get().session(carlsSession).proxy());
        assertTrue(carlsSession.isInvalidated(), "carl's session from before the reset has ended");
    }

    @Test
    void testAnAdminsOwnPasswordIsNotResetHere() throws Exception {
        String hash = this.blog.root.getPasswordHash();
        FakeHttpServletRequest request = this.blog.post(this.blog.root, "userId", "" + this.blog.root.getId());

        assertEquals(ActionResult.redirect("/controller?action=adminUsers"), this.action.execute(request.proxy(),
                new FakeHttpServletResponse().proxy()));

        assertEquals(hash, this.blog.root.getPasswordHash());
        assertEquals("blog.admin.ownpassword", ((Notice) request.session().attribute(Notice.ATTRIBUTE)).getKey());
        assertNull(request.attribute("temporaryPassword"));
    }

    @Test
    void testAnUnknownUserIsNotFound() throws Exception {
        FakeHttpServletResponse response = new FakeHttpServletResponse();

        this.action.execute(this.blog.post(this.blog.root, "userId", "999").proxy(), response.proxy());

        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.status());
        assertFalse(this.blog.users.rows().stream().anyMatch(u -> u.getPasswordHash().startsWith("$2a$")));
    }

}
