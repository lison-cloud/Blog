package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.ActionFactory;
import by.bsuir.blog.action.RegisteredAction;
import by.bsuir.blog.security.Access;
import by.bsuir.blog.security.AccessRule;

class ActionFactoryImplTest {

    private final RegisteredAction home = registered("home");
    private final RegisteredAction login = registered("login");
    private final RegisteredAction postDetail = registered("postDetail");

    private final ActionFactory factory;

    ActionFactoryImplTest() {
        Map<String, RegisteredAction> actions = new HashMap<>();
        actions.put("", this.home);
        actions.put("login", this.login);
        actions.put("postdetail", this.postDetail);
        this.factory = new ActionFactoryImpl(actions);
    }

    private static RegisteredAction registered(String view) {
        Action action = (request, response) -> ActionResult.forward("/WEB-INF/pages/" + view + ".jsp");
        return new RegisteredAction(AccessRule.get(Access.ANYONE), action);
    }

    /** A request whose only supported call is getParameter("action") */
    private static HttpServletRequest requestWithAction(String action) {
        return (HttpServletRequest) Proxy.newProxyInstance(ActionFactoryImplTest.class.getClassLoader(),
                new Class<?>[] { HttpServletRequest.class }, (proxy, method, args) -> {
                    if ("getParameter".equals(method.getName()) && "action".equals(args[0])) {
                        return action;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void testNoActionParameterGivesDefaultAction() {
        assertSame(this.home, this.factory.getAction(requestWithAction(null)).get());
    }

    @Test
    void testEmptyActionParameterGivesDefaultAction() {
        assertSame(this.home, this.factory.getAction(requestWithAction("")).get());
    }

    @Test
    void testActionNameIsCaseInsensitive() {
        assertSame(this.postDetail, this.factory.getAction(requestWithAction("postDetail")).get());
        assertSame(this.postDetail, this.factory.getAction(requestWithAction("POSTDETAIL")).get());
    }

    @Test
    void testActionNameIsLowerCasedIndependentlyOfDefaultLocale() {
        Locale saved = Locale.getDefault();
        try {
            // in Turkish, "I".toLowerCase() is a dotless i, which would miss "login"
            Locale.setDefault(Locale.forLanguageTag("tr"));
            assertSame(this.login, this.factory.getAction(requestWithAction("LOGIN")).get());
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void testActionNamesAreTheRegisteredKeys() {
        assertEquals(new HashSet<>(Arrays.asList("", "login", "postdetail")), this.factory.getActionNames());
    }

    @Test
    void testAnActionCannotBeRegisteredWithoutARule() {
        assertThrows(NullPointerException.class, () -> new RegisteredAction(null, (request, response) -> ActionResult.written()));
        assertThrows(NullPointerException.class, () -> new RegisteredAction(AccessRule.get(Access.ANYONE), null));
    }

    @Test
    void testUnknownActionGivesEmpty() {
        assertFalse(this.factory.getAction(requestWithAction("changeSettings")).isPresent());
        assertFalse(this.factory.getAction(requestWithAction("signin")).isPresent());
        assertFalse(this.factory.getAction(requestWithAction(" login")).isPresent());
    }

}
