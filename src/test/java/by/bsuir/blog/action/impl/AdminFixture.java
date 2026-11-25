package by.bsuir.blog.action.impl;

import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.repository.FakeTransactions;
import by.bsuir.blog.repository.FakeUserInfoRepository;
import by.bsuir.blog.repository.FakeUserRepository;
import by.bsuir.blog.repository.FakeUserRoleRepository;
import by.bsuir.blog.security.CsrfToken;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.impl.UserServiceImpl;
import by.bsuir.blog.service.util.impl.AuthenticationUtilImpl;

/**
 * The real user service on the in-memory repositories, for the tests of the admin actions on users:
 * an admin (root), a second admin (second), a writer (anna) and a user (carl), each with the password
 * {@code <login>-dev}
 */
final class AdminFixture {

    final FakeUserRepository users = new FakeUserRepository();
    final FakeUserInfoRepository infos = new FakeUserInfoRepository();
    final FakePostCommentRepository comments = new FakePostCommentRepository();
    final FakePostRepository posts = new FakePostRepository(this.users.withInfos(this.infos),
            new FakeCategoryRepository(), new FakeTagRepository(), this.comments);
    final UserService userService = new UserServiceImpl(this.users, new FakeUserRoleRepository(), this.infos,
            this.posts, this.comments, new AuthenticationUtilImpl(), new FakeTransactions());

    final UserEntity root = user("root", FakeUserRoleRepository.ADMIN);
    final UserEntity second = user("second", FakeUserRoleRepository.ADMIN);
    final UserEntity anna = user("anna", FakeUserRoleRepository.WRITER);
    final UserEntity carl = user("carl", FakeUserRoleRepository.USER);

    private UserEntity user(String login, long roleId) {
        UserEntity user = new UserEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        // a cheap hash: these tests do not log in with it
        user.setPasswordHash(login + "-hash");
        user.setUserRoleId(roleId);
        return this.users.insert(user);
    }

    /** The session user of this stored user */
    static SessionUser sessionUser(UserEntity user, String role) {
        return new SessionUser(user.getId(), user.getLogin(), role);
    }

    /** A POST by this admin with these parameters, as the controller lets it through */
    FakeHttpServletRequest post(UserEntity by, String... params) {
        FakeHttpSession session = new FakeHttpSession().with(SessionUser.ATTRIBUTE, sessionUser(by, "admin"));
        FakeHttpServletRequest request = FakeHttpServletRequest.post().session(session)
                .param(CsrfToken.PARAMETER, CsrfToken.of(session.proxy()));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return request;
    }
}
