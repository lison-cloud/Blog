package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.security.SessionUser;
import by.bsuir.blog.service.UserService;

class UserCommentActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final Action action = new UserCommentAction(this.blog.postService, userService());

    private final FakeHttpServletResponse response = new FakeHttpServletResponse();

    /** A user service that knows the fixture's logins */
    private static UserService userService() {
        return (UserService) Proxy.newProxyInstance(UserCommentActionTest.class.getClassLoader(),
                new Class<?>[] { UserService.class }, (proxy, method, args) -> {
                    if ("getByLogin".equals(method.getName())) {
                        String login = (String) args[0];
                        if (!login.matches("anna|boris|carl|admin")) {
                            return Optional.empty();
                        }
                        User user = new User();
                        user.setLogin(login);
                        return Optional.of(user);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    UserCommentActionTest() {
        PostEntity pools = this.blog.post("pools", this.blog.anna);
        PostEntity draft = this.blog.draft("secret", this.blog.anna);
        this.blog.comment(pools, this.blog.carl, "First");
        this.blog.comment(pools, this.blog.carl, "Second");
        this.blog.comment(pools, this.blog.boris, "Not carl's");
        this.blog.comment(draft, this.blog.carl, "On a draft");
    }

    @SuppressWarnings("unchecked")
    private List<Post> postsShown(String login, SessionUser viewer) throws Exception {
        FakeHttpServletRequest request = viewer == null
                ? FakeHttpServletRequest.get().session(new FakeHttpSession())
                : ActionFixture.request("GET", viewer);
        request.param(Action.USER_LOGIN, login);
        assertEquals("/WEB-INF/pages/userComment.jsp", this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals(login, ((User) request.attribute("user")).getLogin());
        return (List<Post>) request.attribute("posts");
    }

    private static List<String> slugs(List<Post> posts) {
        return posts.stream().map(Post::getSlug).collect(Collectors.toList());
    }

    @Test
    void testEachPostOnceWithTheUsersCommentsOnly() throws Exception {
        List<Post> posts = postsShown("carl", null);

        assertEquals(1, posts.size());
        Post pools = posts.get(0);
        assertEquals("pools", pools.getSlug());
        assertEquals("Title of pools", pools.getTitle());
        assertEquals("anna", pools.getUserLogin());
        assertEquals(2, pools.getComments().size());
        assertTrue(pools.getComments().stream().allMatch(c -> "carl".equals(c.getUserLogin())));
    }

    @Test
    void testDraftIsLeftOutForOthers() throws Exception {
        assertEquals(1, postsShown("carl", this.blog.carl).size());
        assertEquals(1, postsShown("carl", this.blog.boris).size());
    }

    @Test
    void testDraftIsListedForItsAuthorAndAdmins() throws Exception {
        assertEquals(2, slugs(postsShown("carl", this.blog.anna)).size());
        assertTrue(slugs(postsShown("carl", this.blog.admin)).contains("secret"));
    }

    @Test
    void testUserWithoutCommentsGetsAnEmptyList() throws Exception {
        assertTrue(postsShown("anna", null).isEmpty());
    }

    @Test
    void testUnknownUserIsNotFound() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get().session(new FakeHttpSession())
                .param(Action.USER_LOGIN, "nobody");

        assertEquals("/WEB-INF/pages/notFound.jsp", this.action.execute(request.proxy(), this.response.proxy()));
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.response.status());
    }
}
