package by.bsuir.blog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import javax.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.mapper.ConnectionPool;

class CompositionRootTest {

    /** Every action name the views link to or post to, as they spell it */
    private static final String[] VIEW_ACTIONS = { "latestPost", "login", "logout", "signUp", "postDetail",
            "userProfile", "userPost", "userComment", "userHome", "writePost", "sendPost", "sendComment",
            "relatedPost" };

    /** A pool that fails the test if anything borrows from it */
    private static ConnectionPool unusedPool() {
        return (ConnectionPool) Proxy.newProxyInstance(CompositionRootTest.class.getClassLoader(),
                new Class<?>[] { ConnectionPool.class }, (proxy, method, args) -> {
                    if ("toString".equals(method.getName())) {
                        return "unusedPool";
                    }
                    throw new AssertionError("building the application must not use the pool: " + method.getName());
                });
    }

    /** A request whose only supported call is getParameter("action") */
    private static HttpServletRequest requestWithAction(String action) {
        return (HttpServletRequest) Proxy.newProxyInstance(CompositionRootTest.class.getClassLoader(),
                new Class<?>[] { HttpServletRequest.class }, (proxy, method, args) -> {
                    if ("getParameter".equals(method.getName()) && "action".equals(args[0])) {
                        return action;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void testBuildsWithoutTouchingTheDatabaseAndRegistersEveryActionTheViewsUse() {
        ActionFactory factory = CompositionRoot.buildActionFactory(unusedPool());

        assertTrue(factory.getAction(requestWithAction(null)).isPresent());
        for (String action : VIEW_ACTIONS) {
            assertTrue(factory.getAction(requestWithAction(action)).isPresent(), action);
        }
        // hidden until phase 5
        assertFalse(factory.getAction(requestWithAction("changeSettings")).isPresent());
    }

}
