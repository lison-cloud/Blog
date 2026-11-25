package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.FakeCategoryRepository;
import by.bsuir.blog.repository.FakePostCommentRepository;
import by.bsuir.blog.repository.FakePostRepository;
import by.bsuir.blog.repository.FakeTagRepository;
import by.bsuir.blog.service.impl.PostCommentServiceImpl;

class SendCommentActionTest {

    private final FakePostCommentRepository comments = new FakePostCommentRepository();
    private final FakePostRepository posts = new FakePostRepository(new FakeCategoryRepository(),
            new FakeTagRepository(), this.comments);

    private final Action action = new SendCommentAction(new PostCommentServiceImpl(this.posts, this.comments));

    /** The status the action set, 200 if none */
    private int status = HttpServletResponse.SC_OK;

    SendCommentActionTest() {
        PostEntity post = new PostEntity();
        post.setSlug("pools");
        this.posts.insert(post);
    }

    /** A request from the logged-in user anna with these parameters; nothing else is supported */
    private static HttpServletRequest request(Map<String, String> parameters) {
        HttpSession session = (HttpSession) Proxy.newProxyInstance(SendCommentActionTest.class.getClassLoader(),
                new Class<?>[] { HttpSession.class }, (proxy, method, args) -> {
                    if ("getAttribute".equals(method.getName()) && Action.LOGIN_PARAM.equals(args[0])) {
                        return "anna";
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        return (HttpServletRequest) Proxy.newProxyInstance(SendCommentActionTest.class.getClassLoader(),
                new Class<?>[] { HttpServletRequest.class }, (proxy, method, args) -> {
                    if ("getSession".equals(method.getName())) {
                        return session;
                    }
                    if ("getParameter".equals(method.getName())) {
                        return parameters.get(args[0]);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private HttpServletResponse response() {
        return (HttpServletResponse) Proxy.newProxyInstance(SendCommentActionTest.class.getClassLoader(),
                new Class<?>[] { HttpServletResponse.class }, (proxy, method, args) -> {
                    if ("setStatus".equals(method.getName())) {
                        this.status = (Integer) args[0];
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Map<String, String> comment(String slug, String text) {
        Map<String, String> parameters = new HashMap<>();
        parameters.put(Action.SLUG_PARAM, slug);
        parameters.put(Action.COMMENT_CONTENT, text);
        return parameters;
    }

    @Test
    void testCommentOnAnExistingPostIsStored() throws Exception {
        String view = this.action.execute(request(comment("pools", "Nice post")), response());

        assertEquals("/blog", view);
        assertEquals(HttpServletResponse.SC_OK, this.status);
        assertEquals("Nice post", this.comments.rows().get(0).getText());
    }

    @Test
    void testCommentOnAMissingPostIsNotFound() throws Exception {
        String view = this.action.execute(request(comment("no-such-post", "Nice post")), response());

        assertEquals("/WEB-INF/pages/notFound.jsp", view);
        assertEquals(HttpServletResponse.SC_NOT_FOUND, this.status);
        assertTrue(this.comments.rows().isEmpty());
    }

}
