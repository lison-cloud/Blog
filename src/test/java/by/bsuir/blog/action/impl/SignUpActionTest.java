package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserInfoRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.impl.UserServiceImpl;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

/** {@link SignUpAction} with the real user service on the in-memory repositories */
class SignUpActionTest {

    private final FakeUserRepository users = new FakeUserRepository();
    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final Action action = new SignUpAction(new UserServiceImpl(this.users, new FakeUserRoleRepository(),
            new FakeUserInfoRepository(), new FakePostRepository(this.users, new FakeCategoryRepository(),
                    new FakeTagRepository(), this.comments),
            this.comments, new AuthenticationUtilImpl(), new FakeTransactions()));

    private static FakeHttpServletRequest signUp(String password, String repeat) {
        FakeHttpServletRequest request = FakeHttpServletRequest.post().session(new FakeHttpSession())
                .param(Action.EMAIL_PARAM, "dora@example.com").param(Action.LOGIN_PARAM, "dora")
                .param(Action.PASSWD_PARAM, password);
        return repeat == null ? request : request.param(Action.PASSWD_REPEAT_PARAM, repeat);
    }

    private ActionResult run(FakeHttpServletRequest request) throws Exception {
        return this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy());
    }

    @Test
    void testMatchingPasswordsCreateTheAccountAndLogIn() throws Exception {
        FakeHttpServletRequest request = signUp("dora-dev", "dora-dev");

        assertEquals(ActionResult.home(), run(request));

        assertEquals(1, this.users.rows().size());
        assertEquals("dora", ((SessionUser) request.session().attribute(SessionUser.ATTRIBUTE)).getLogin());
    }

    @Test
    void testDifferentPasswordsShowTheFormAgainAndCreateNothing() throws Exception {
        for (FakeHttpServletRequest request : new FakeHttpServletRequest[] { signUp("dora-dev", "dora-deV"),
                signUp("dora-dev", null), signUp("dora-dev", "") }) {
            assertEquals(ActionResult.forward("/WEB-INF/pages/signUp.jsp"), run(request));
            assertEquals(true, request.attribute("signup_failure"));
            assertEquals("blog.passwordmismatch", request.attribute("failure_message"));
            assertNull(request.session().attribute(SessionUser.ATTRIBUTE));
        }
        assertTrue(this.users.rows().isEmpty());
    }

}
