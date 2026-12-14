package by.bsuir.blog.service.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SlugUtilTest {

    private static void assertSlug(String expected, String title) {
        assertEquals(expected, SlugUtil.slugOf(title), title);
    }

    @Test
    void testLatinTitleBecomesLowerCaseWordsJoinedByHyphens() {
        assertSlug("connection-pools-in-java-8", "Connection Pools in Java 8");
        assertSlug("hello-world", "  Hello,   World!  ");
    }

    @Test
    void testRussianIsTransliterated() {
        assertSlug("privet-mir", "Привет, мир!");
        assertSlug("shchuka-i-ezh", "Щука и ёж");
        assertSlug("zhurnal-chitatelya", "Журнал читателя");
        assertSlug("obem-i-podezd", "Объём и подъезд");
        assertSlug("eto-yula-tsirk-khleb", "Это юла, цирк, хлеб");
        assertSlug("moy-kray", "Мой край");
        assertSlug("vyshe-myshey", "ВЫШЕ МЫШЕЙ");
    }

    @Test
    void testBelarusianAndUkrainianLettersAreTransliterated() {
        assertSlug("belarus", "Беларусь");
        assertSlug("yizhak-yevropa-ganok", "Їжак Європа ґанок");
        assertSlug("vulitsa", "Вуліца");
        assertSlug("pauza", "Паўза");
    }

    @Test
    void testDecomposedCyrillicIsTreatedLikeComposed() {
        // "й" and "ё" written as a base letter plus a combining mark
        assertSlug("moy-ezh", "Мой ёж");
    }

    @Test
    void testAccentsAreDroppedAndOtherScriptsSeparate() {
        assertSlug("cafe-creme", "Café crème");
        assertSlug("java-ok", "Java 日本 ok");
    }

    @Test
    void testPunctuationSeparatesWordsAndIsNeverKept() {
        assertSlug("the-most-interesting-c-net-blogs-and-websites", "The most interesting C# / .NET blogs and websites");
        assertSlug("c-vs-java", "C++ vs. Java");
        assertSlug("a-b", "a---b");
        assertSlug("a-b", "--a__b--");
        assertSlug("100-percent", "100% percent");
    }

    @Test
    void testTitleWithNothingToKeepGetsTheFallback() {
        assertSlug(SlugUtil.FALLBACK, "!!!");
        assertSlug(SlugUtil.FALLBACK, "日本語");
        assertSlug(SlugUtil.FALLBACK, "");
        assertSlug(SlugUtil.FALLBACK, null);
    }

    @Test
    void testOnlyAsciiLettersDigitsAndSingleHyphens() {
        String slug = SlugUtil.slugOf("Ärger — «Ёлки-палки», 2026 год; ½ & ∞?");
        assertTrue(slug.matches("[a-z0-9]+(-[a-z0-9]+)*"), slug);
        assertEquals("arger-elki-palki-2026-god", slug);
    }

    @Test
    void testLongTitleIsCutAtAWordBoundary() {
        // 75 characters, the longest p_title; "щ" alone gives four letters
        String title = "Щедрый щегол щеголял ещё щёточкой щетины, щурясь, щёлкая щипцами щавель ща";
        String slug = SlugUtil.slugOf(title);

        assertTrue(slug.length() <= SlugUtil.MAX_LENGTH, slug);
        assertTrue(slug.startsWith("shchedryy-shchegol-"), slug);
        // cut between words: "shchavel" is whole and "shcha" is left out
        assertEquals("shchedryy-shchegol-shchegolyal-eshche-shchetochkoy-shchetiny-shchuryas", slug);
    }

    @Test
    void testLongWordIsCutHard() {
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            word.append("щ");
        }
        String slug = SlugUtil.slugOf(word.toString());
        assertEquals(SlugUtil.MAX_LENGTH, slug.length());
    }

    @Test
    void testSuffixForATakenSlugStillFitsTheColumn() {
        assertEquals("privet-mir-2", SlugUtil.withSuffix("privet-mir", 2));
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            word.append("щ");
        }
        assertTrue(SlugUtil.withSuffix(SlugUtil.slugOf(word.toString()), 999).length() <= 100);
    }

}
