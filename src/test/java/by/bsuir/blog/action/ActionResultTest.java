package by.bsuir.blog.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ActionResultTest {

    @Test
    void testEachResultSaysWhatToDoAndWhere() {
        assertEquals(ActionResult.Kind.FORWARD, ActionResult.forward("/WEB-INF/pages/main.jsp").getKind());
        assertEquals("/WEB-INF/pages/main.jsp", ActionResult.forward("/WEB-INF/pages/main.jsp").getPath());
        assertEquals(ActionResult.Kind.REDIRECT, ActionResult.redirect("/controller?action=settings").getKind());
        assertEquals("/controller?action=settings", ActionResult.redirect("/controller?action=settings").getPath());
        assertEquals(ActionResult.Kind.WRITTEN, ActionResult.written().getKind());
        assertNull(ActionResult.written().getPath());
    }

    @Test
    void testHomeIsARedirectToTheControllerWithoutAnAction() {
        assertEquals(ActionResult.redirect("/controller"), ActionResult.home());
    }

    @Test
    void testResultsThatDoTheSameAreEqual() {
        assertEquals(ActionResult.forward("/WEB-INF/pages/main.jsp"), ActionResult.forward("/WEB-INF/pages/main.jsp"));
        assertEquals(ActionResult.forward("/a").hashCode(), ActionResult.forward("/a").hashCode());
        assertNotEquals(ActionResult.forward("/controller"), ActionResult.redirect("/controller"));
        assertNotEquals(ActionResult.redirect("/controller"), ActionResult.redirect("/controller?action=x"));
    }

    @Test
    void testOnlyPathsInsideTheApplicationAreAccepted() {
        // the context path is the controller's to add, and another host is never a redirect's target
        for (String path : new String[] { null, "", "controller", "//evil.example/", "https://evil.example/" }) {
            assertThrows(IllegalArgumentException.class, () -> ActionResult.redirect(path), String.valueOf(path));
            assertThrows(IllegalArgumentException.class, () -> ActionResult.forward(path), String.valueOf(path));
        }
    }
}
