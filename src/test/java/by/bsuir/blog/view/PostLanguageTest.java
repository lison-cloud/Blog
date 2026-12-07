package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PostLanguageTest {

    @Test
    void testAPostInTheOtherLanguageIsMarked() {
        assertEquals(" lang=\"ru\"", PostLanguage.langAttribute("ru", "en"));
        assertEquals(" lang=\"en\"", PostLanguage.langAttribute("en", "ru"));
    }

    @Test
    void testAPostInThePagesLanguageIsNotMarked() {
        assertEquals("", PostLanguage.langAttribute("en", "en"));
        assertEquals("", PostLanguage.langAttribute("ru", "ru"));
    }

    @Test
    void testOnlyAPostLanguageIsEverWritten() {
        // whatever a row might hold, nothing but en or ru reaches the markup
        assertEquals("", PostLanguage.langAttribute(null, "en"));
        assertEquals("", PostLanguage.langAttribute("\"><", "en"));
        assertEquals("", PostLanguage.langAttribute("de", "en"));
    }
}
