package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AboutTextTest {

    private final AboutText texts = AboutText.fromClassPath();

    @Test
    void testThereIsATextInEachLanguage() {
        String english = this.texts.in("en");
        String russian = this.texts.in("ru");

        assertTrue(english.contains("multi-author blog"), english);
        assertTrue(russian.contains("блог нескольких авторов"), russian);
        assertNotEquals(english, russian);
    }

    @Test
    void testAnotherLanguageGetsTheEnglishText() {
        assertEquals(this.texts.in("en"), this.texts.in("de"));
        assertEquals(this.texts.in("en"), this.texts.in(null));
    }

    /** The page's <h1> is its title, so the text's headings must render below it, and links must work */
    @Test
    void testTheTextsRenderWithSectionHeadingsAndLinksOnly() {
        for (String language : new String[] { "en", "ru" }) {
            String html = Markdown.html(this.texts.in(language));

            assertFalse(html.contains("<h1"), language);
            assertEquals(6, html.split("<h2>", -1).length - 1, language);
            assertTrue(html.contains("href=\"controller?action=signUp\""), language);
            // relative to /about, which sits right under the context path
            assertTrue(html.contains("href=\"author/admin\""), language);
            assertTrue(html.contains("href=\"feed.xml\""), language);
            assertFalse(html.contains("<script"), language);
            // the licence of posts and comments (CC BY 4.0) and the code's (MIT)
            assertTrue(html.contains("href=\"https://creativecommons.org/licenses/by/4.0/deed." + language + "\""), language);
            assertTrue(html.contains("MIT"), language);
        }
    }

    @Test
    void testTheTextsAreGivenInTheConstructorForTests() {
        Map<String, String> given = new HashMap<>();
        given.put("en", "Hello");
        given.put("ru", "Привет");

        assertEquals("Привет", new AboutText(given).in("ru"));
        assertEquals("Hello", new AboutText(given).in("fr"));
    }
}
