package by.bsuir.blog.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AccessRuleTest {

    @Test
    void testGetAcceptsGetAndHeadOnly() {
        AccessRule rule = AccessRule.get(Access.ANYONE);

        assertTrue(rule.allowsMethod("GET"));
        assertTrue(rule.allowsMethod("HEAD"));
        assertFalse(rule.allowsMethod("POST"));
        assertFalse(rule.allowsMethod("PUT"));
        assertEquals("GET, HEAD", rule.allowHeader());
    }

    @Test
    void testPostAcceptsPostOnly() {
        AccessRule rule = AccessRule.post(Access.MEMBER);

        assertTrue(rule.allowsMethod("POST"));
        assertFalse(rule.allowsMethod("GET"));
        assertFalse(rule.allowsMethod("HEAD"));
        assertEquals("POST", rule.allowHeader());
        assertEquals(Access.MEMBER, rule.getAccess());
    }

    @Test
    void testGetAndPostAcceptsBoth() {
        AccessRule rule = AccessRule.getAndPost(Access.ANYONE);

        assertTrue(rule.allowsMethod("GET"));
        assertTrue(rule.allowsMethod("POST"));
        assertFalse(rule.allowsMethod("DELETE"));
        assertEquals("GET, HEAD, POST", rule.allowHeader());
    }

    @Test
    void testARuleNeedsAnAccess() {
        assertThrows(NullPointerException.class, () -> AccessRule.get(null));
    }

}
