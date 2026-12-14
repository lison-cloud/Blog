package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PluralTest {

    private static void assertForm(String form, String language, long... counts) {
        for (long count : counts) {
            assertEquals(form, Plural.form(count, language), language + " " + count);
        }
    }

    @Test
    void testEnglishHasOneForOneAndManyForEveryOtherNumber() {
        assertForm(Plural.ONE, "en", 1);
        assertForm(Plural.MANY, "en", 0, 2, 3, 4, 5, 11, 21, 101, 1000);
    }

    @Test
    void testRussianOneEndsInOneButNotInEleven() {
        assertForm(Plural.ONE, "ru", 1, 21, 31, 101, 121, 1001);
        assertForm(Plural.MANY, "ru", 11, 111, 211);
    }

    @Test
    void testRussianFewEndsInTwoToFourButNotInTwelveToFourteen() {
        assertForm(Plural.FEW, "ru", 2, 3, 4, 22, 23, 24, 102, 1034);
        assertForm(Plural.MANY, "ru", 12, 13, 14, 112, 113, 114);
    }

    @Test
    void testRussianManyIsEveryOtherNumberZeroIncluded() {
        assertForm(Plural.MANY, "ru", 0, 5, 6, 9, 10, 15, 20, 25, 30, 100, 1000);
    }

    @Test
    void testTheKeyIsTheBaseAndTheForm() {
        assertEquals("blog.commentcount.one", Plural.key("blog.commentcount", 1, "en"));
        assertEquals("blog.commentcount.many", Plural.key("blog.commentcount", 0, "en"));
        assertEquals("blog.commentcount.few", Plural.key("blog.commentcount", 3, "ru"));
        assertEquals("blog.commentcount.many", Plural.key("blog.commentcount", 5, "ru"));
    }

    @Test
    void testAnUnknownLanguageIsEnglish() {
        assertForm(Plural.ONE, null, 1);
        assertForm(Plural.MANY, "de", 2, 21);
    }
}
