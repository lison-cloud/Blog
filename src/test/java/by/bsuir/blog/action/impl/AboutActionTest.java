package by.bsuir.blog.action.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.controller.FakeHttpServletRequest;
import by.bsuir.blog.controller.FakeHttpServletResponse;
import by.bsuir.blog.controller.FakeHttpSession;
import by.bsuir.blog.view.AboutText;
import by.bsuir.blog.view.SidebarContent;
import by.bsuir.blog.view.ViewSession;

class AboutActionTest {

    private final ActionFixture blog = new ActionFixture();
    private final AboutAction action;

    AboutActionTest() {
        Map<String, String> texts = new HashMap<>();
        texts.put("en", "About, in English");
        texts.put("ru", "О блоге, по-русски");
        this.action = new AboutAction(new AboutText(texts), this.blog.sidebar);
        this.blog.post("pools", this.blog.anna);
    }

    @Test
    void testAnAnonymousReaderGetsTheEnglishTextAndTheSidebarWithoutASession() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get();

        ActionResult result = this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy());

        assertEquals(ActionResult.forward("/WEB-INF/pages/about.jsp"), result);
        assertEquals("About, in English", request.attribute(AboutAction.ABOUT_TEXT));
        assertNotNull(request.attribute(SidebarContent.ATTRIBUTE));
        assertNull(request.session());
    }

    @Test
    void testAReaderWhoChoseRussianGetsTheRussianText() throws Exception {
        FakeHttpServletRequest request = FakeHttpServletRequest.get()
                .session(new FakeHttpSession().with(ViewSession.LANGUAGE_ATTRIBUTE, "ru"));

        this.action.execute(request.proxy(), new FakeHttpServletResponse().proxy());

        assertEquals("О блоге, по-русски", request.attribute(AboutAction.ABOUT_TEXT));
    }
}
