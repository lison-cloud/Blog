package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TextFormatTest {

    @Test
    void testNullAndBlankTextGiveNothing() {
        assertEquals("", TextFormat.paragraphs(null));
        assertEquals("", TextFormat.paragraphs(""));
        assertEquals("", TextFormat.paragraphs(" \n\n \t\n"));
    }

    @Test
    void testOneLineIsOneParagraph() {
        assertEquals("<p>Hello</p>", TextFormat.paragraphs("Hello"));
    }

    @Test
    void testBlankLinesSeparateParagraphs() {
        assertEquals("<p>One</p>\n<p>Two</p>\n<p>Three</p>",
                TextFormat.paragraphs("One\n\nTwo\n\n\n\nThree"));
    }

    @Test
    void testALineOfWhitespaceCountsAsBlank() {
        assertEquals("<p>One</p>\n<p>Two</p>", TextFormat.paragraphs("One\n   \t\nTwo"));
    }

    @Test
    void testSingleLineBreaksBecomeBr() {
        assertEquals("<p>Roses are red,<br>\nviolets are blue</p>",
                TextFormat.paragraphs("Roses are red,\nviolets are blue"));
    }

    @Test
    void testWindowsAndOldMacLineEndings() {
        assertEquals("<p>a<br>\nb</p>\n<p>c</p>", TextFormat.paragraphs("a\r\nb\r\n\r\nc"));
        assertEquals("<p>a</p>\n<p>b</p>", TextFormat.paragraphs("a\r\rb"));
    }

    @Test
    void testSurroundingWhitespaceIsDropped() {
        assertEquals("<p>a</p>\n<p>b</p>", TextFormat.paragraphs("\n\n  a  \n\n\tb\n\n"));
    }

    @Test
    void testMarkupIsEscaped() {
        assertEquals("<p>&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;</p>",
                TextFormat.paragraphs("<script>alert('x')</script>"));
        assertEquals("<p>&lt;b&gt;bold&lt;/b&gt;<br>\n&lt;p&gt;</p>", TextFormat.paragraphs("<b>bold</b>\n<p>"));
    }

    @Test
    void testAmpersandsAndQuotesAreEscaped() {
        assertEquals("<p>Tom &amp; &#34;Jerry&#34; &amp;amp;</p>", TextFormat.paragraphs("Tom & \"Jerry\" &amp;"));
    }

    @Test
    void testCyrillicIsKeptAsIs() {
        assertEquals("<p>Привет,<br>\nмир</p>", TextFormat.paragraphs("Привет,\nмир"));
    }
}
