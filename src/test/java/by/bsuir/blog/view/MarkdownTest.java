package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class MarkdownTest {

    /** An attribute that holds an address with a scheme that can run script or embed a document */
    private static final Pattern UNSAFE_ADDRESS = Pattern
            .compile("(?i)(href|src)\\s*=\\s*[\"']?\\s*(javascript|vbscript|data):");

    /**
     * The HTML must hold no element, event handler or address that can run script or load a document
     * (as text, escaped, they are harmless)
     */
    private static void assertHarmless(String html) {
        String lower = html.toLowerCase();
        assertFalse(lower.contains("<script"), html);
        assertFalse(lower.contains("<iframe"), html);
        assertFalse(lower.contains("<style"), html);
        assertFalse(lower.matches("(?s).*<[a-z]+[^>]*\\son[a-z]+\\s*=.*"), html);
        assertFalse(UNSAFE_ADDRESS.matcher(html).find(), html);
    }

    // --- safety ---

    @Test
    void testAScriptElementIsShownAsText() {
        String html = Markdown.html("Hello <script>alert(1)</script> world");

        assertEquals("<p>Hello &lt;script&gt;alert(1)&lt;/script&gt; world</p>\n", html);
    }

    @Test
    void testAnHtmlBlockIsShownAsText() {
        String html = Markdown.html("<div onclick=\"alert(1)\">\n<img src=x onerror=alert(1)>\n</div>");

        assertHarmless(html);
        assertTrue(html.contains("&lt;div onclick=&quot;alert(1)&quot;&gt;"), html);
        assertTrue(html.contains("&lt;img src=x onerror=alert(1)&gt;"), html);
    }

    @Test
    void testInlineHtmlAndCommentsAreShownAsText() {
        String html = Markdown.html("a <b onmouseover=\"x()\">bold</b> <!-- hidden --> <a href=\"javascript:x()\">y</a>");

        assertHarmless(html);
        assertTrue(html.contains("&lt;b onmouseover=&quot;x()&quot;&gt;bold&lt;/b&gt;"), html);
        assertTrue(html.contains("&lt;!-- hidden --&gt;"), html);
    }

    @Test
    void testJavascriptLinksAreRefused() {
        for (String target : new String[] { "javascript:alert(1)", "JavaScript:alert(1)", " javascript:alert(1)",
                "javascript&#58;alert(1)", "java&#9;script:alert(1)", "&#x6A;avascript:alert(1)",
                "<javascript:alert(1)>", "<java\tscript:alert(1)>", "vbscript:msgbox(1)",
                "data:text/html;base64,PHNjcmlwdD5hbGVydCgxKTwvc2NyaXB0Pg==" }) {
            String html = Markdown.html("[click](" + target + ")");

            assertHarmless(html);
            assertTrue(html.contains("<a rel=\"nofollow\" href=\"\">click</a>"), target + " gave " + html);
        }
    }

    @Test
    void testAutolinksAndReferenceLinksAreCheckedToo() {
        assertHarmless(Markdown.html("<javascript:alert(1)>"));
        String reference = Markdown.html("[click][x]\n\n[x]: javascript:alert(1)");

        assertHarmless(reference);
        assertTrue(reference.contains("<a rel=\"nofollow\" href=\"\">click</a>"), reference);
    }

    @Test
    void testUnsafeImagesAreRefused() {
        for (String target : new String[] { "javascript:alert(1)", "data:image/svg+xml;base64,PHN2Zz4=",
                "mailto:a@example.com" }) {
            String html = Markdown.html("![picture](" + target + ")");

            assertHarmless(html);
            assertTrue(html.contains("<img src=\"\" alt=\"picture\" />"), target + " gave " + html);
        }
    }

    @Test
    void testSafeLinksAreKept() {
        // the renderer adds rel="nofollow" to every link it checks
        assertEquals("<p><a rel=\"nofollow\" href=\"https://example.com/a?b=1&amp;c=2\">site</a></p>\n",
                Markdown.html("[site](https://example.com/a?b=1&c=2)"));
        assertTrue(Markdown.html("[me](mailto:me@example.com)").contains("href=\"mailto:me@example.com\""));
        assertTrue(Markdown.html("[post](/blog/controller?action=postDetail&postSlug=x)")
                .contains("href=\"/blog/controller?action=postDetail&amp;postSlug=x\""));
        assertTrue(Markdown.html("[part](#section)").contains("href=\"#section\""));
        // a colon after a slash is part of the path; before any slash it ends an unknown scheme
        assertTrue(Markdown.html("[file](notes/a:b.txt)").contains("href=\"notes/a:b.txt\""));
        assertTrue(Markdown.html("[file](a:b.txt)").contains("href=\"\""));
        assertTrue(Markdown.html("![logo](https://example.com/logo.png)")
                .contains("<img src=\"https://example.com/logo.png\" alt=\"logo\" />"));
    }

    @Test
    void testAttributeValuesCannotBreakOut() {
        String html = Markdown.html("[x](https://example.com/\"onmouseover=\"alert(1) \"title\")");

        assertHarmless(html);
        assertFalse(html.contains("\"onmouseover"), html);
    }

    @Test
    void testEntitiesAndSpecialCharactersAreEscapedOnce() {
        assertEquals("<p>a &amp; b &lt; c &gt; d &quot;e&quot; 'f'</p>\n", Markdown.html("a & b < c > d \"e\" 'f'"));
        // a character reference is decoded by Markdown and escaped again, so it shows as the character
        assertEquals("<p>&lt;tag&gt; &amp; ©</p>\n", Markdown.html("&lt;tag&gt; &amp; &copy;"));
        assertEquals("<p><code>&lt;b&gt;&amp;amp;</code></p>\n", Markdown.html("`<b>&amp;`"));
    }

    @Test
    void testCodeBlocksEscapeTheirContent() {
        String html = Markdown.html("```html\n<script>alert(1)</script>\n```");

        assertEquals("<pre tabindex=\"0\"><code class=\"language-html\">&lt;script&gt;alert(1)&lt;/script&gt;\n</code></pre>\n", html);
    }

    @Test
    void testTheLanguageOfACodeBlockCannotAddAnAttribute() {
        String html = Markdown.html("```\" onclick=\"alert(1)\nx\n```");

        assertHarmless(html);
    }

    @Test
    void testAReferenceDefinitionForAnImageIsCheckedToo() {
        String html = Markdown.html("![picture][x]\n\n[x]: data:image/svg+xml;base64,PHN2Zz4=");

        assertHarmless(html);
        assertTrue(html.contains("<img src=\"\" alt=\"picture\" />"), html);
    }

    @Test
    void testDeeplyNestedInputIsRenderedWithoutOverflowingTheStack() {
        // commonmark-java caps inline nesting (100 levels by default since 0.30.0); a post body
        // like this once overflowed the stack while rendering
        String emphasis = "*".repeat(20_000) + "x" + "*".repeat(20_000);
        String images = "![".repeat(20_000) + "x" + "](javascript:alert(1))".repeat(20_000);

        assertTrue(Markdown.html(emphasis).contains("x"));
        assertHarmless(Markdown.html(images));
        assertTrue(Markdown.text(images).contains("x"));
    }

    @Test
    void testNullAndEmptyGiveNothing() {
        assertEquals("", Markdown.html(null));
        assertEquals("", Markdown.html(""));
        assertEquals("", Markdown.text(null));
        assertEquals("", Markdown.excerpt(null, 10));
    }

    // --- the supported syntax ---

    @Test
    void testParagraphsAndLineBreaks() {
        assertEquals("<p>one<br>\ntwo</p>\n<p>three</p>\n", Markdown.html("one\ntwo\n\nthree"));
        assertEquals("<p>one<br>\ntwo</p>\n", Markdown.html("one\r\ntwo"));
    }

    @Test
    void testHeadings() {
        // one level lower: the post's title is the page's h1
        assertEquals("<h2>Title</h2>\n<h3>Part</h3>\n<h4>Detail</h4>\n", Markdown.html("# Title\n## Part\n### Detail"));
        assertEquals("<h3>Setext</h3>\n", Markdown.html("Setext\n---"));
        assertEquals("<h6>Five</h6>\n<h6>Six</h6>\n", Markdown.html("##### Five\n###### Six"));
    }

    @Test
    void testEmphasisStrongAndNested() {
        assertEquals("<p><em>a</em> <strong>b</strong> <em>c</em></p>\n", Markdown.html("*a* **b** _c_"));
        assertEquals("<p><strong>bold <em>and italic</em> text</strong></p>\n",
                Markdown.html("**bold *and italic* text**"));
        assertEquals("<p><em><strong>both</strong></em></p>\n", Markdown.html("***both***"));
        // an unmatched marker stays as typed
        assertEquals("<p>2 * 3 = 6</p>\n", Markdown.html("2 * 3 = 6"));
        assertEquals("<p>snake_case_name</p>\n", Markdown.html("snake_case_name"));
    }

    @Test
    void testInlineCodeAndCodeBlocks() {
        assertEquals("<p>use <code>List&lt;String&gt;</code></p>\n", Markdown.html("use `List<String>`"));
        assertEquals("<pre tabindex=\"0\"><code class=\"language-java\">int a = 1;\n</code></pre>\n",
                Markdown.html("```java\nint a = 1;\n```"));
        assertEquals("<pre tabindex=\"0\"><code>indented\n</code></pre>\n", Markdown.html("    indented"));
    }

    @Test
    void testLists() {
        assertEquals("<ul>\n<li>one</li>\n<li>two</li>\n</ul>\n", Markdown.html("- one\n- two"));
        assertEquals("<ol>\n<li>first</li>\n<li>second</li>\n</ol>\n", Markdown.html("1. first\n2. second"));
        assertEquals("<ul>\n<li>outer\n<ul>\n<li>inner</li>\n</ul>\n</li>\n</ul>\n", Markdown.html("- outer\n  - inner"));
    }

    @Test
    void testBlockQuotes() {
        assertEquals("<blockquote>\n<p>quoted <em>text</em></p>\n</blockquote>\n", Markdown.html("> quoted *text*"));
    }

    @Test
    void testCyrillicPassesUnchanged() {
        assertEquals("<h3>Пулы соединений</h3>\n<p><strong>Важно</strong>: «кавычки» — тире</p>\n",
                Markdown.html("## Пулы соединений\n\n**Важно**: «кавычки» — тире"));
    }

    // --- plain text for excerpts ---

    @Test
    void testTextDropsTheMarkupAndKeepsTheWords() {
        String text = Markdown.text("# Title\n\nSome **bold** and `code` with a [link](https://example.com).\n\n"
                + "- one\n- two\n\n> quote\n\n```\nint a;\n```");

        assertEquals("Title\n\nSome bold and code with a link.\n\none\n\ntwo\n\nquote\n\nint a;", text);
    }

    @Test
    void testTextKeepsRawHtmlAsTypedForEscapingLater() {
        assertEquals("a <script>x</script> b", Markdown.text("a <script>x</script> b"));
        assertEquals("<p>a &lt;script&gt;x&lt;/script&gt; b</p>", TextFormat.paragraphs(Markdown.text("a <script>x</script> b")));
    }

    @Test
    void testExcerptCutsThePlainText() {
        assertEquals("Bold words", Markdown.excerpt("**Bold** words", 400));
        assertEquals("abcdefg...", Markdown.excerpt("*abcdefghijklmn*", 10));
    }

    // --- the seed posts ---

    /** The p_content values of the posts in seed-dev.sql, unquoted as MySQL reads them */
    private static List<String> seedPosts() throws IOException {
        String sql = new String(Files.readAllBytes(Paths.get("src/main/sql/seed-dev.sql")), StandardCharsets.UTF_8);
        Matcher insert = Pattern.compile("INSERT INTO post\\(.*?\\)\\s*VALUES \\((.*?)\\);", Pattern.DOTALL)
                .matcher(sql);
        List<String> contents = new ArrayList<>();
        while (insert.find()) {
            // the values are (user, category, 'title', 'content', ...): the second string literal
            // runs of plain characters are matched possessively, so that the regex engine does not
            // recurse once per character of a long post (it overflowed the stack now and then)
            Matcher literal = Pattern.compile("'((?:[^'\\\\]++|''|\\\\.)*+)'", Pattern.DOTALL).matcher(insert.group(1));
            literal.find();
            literal.find();
            contents.add(literal.group(1).replace("''", "'").replaceAll("\\\\(.)", "$1"));
        }
        return contents;
    }

    @Test
    void testTheSeedPostsRenderAsPlainParagraphs() throws IOException {
        List<String> posts = seedPosts();
        assertEquals(4, posts.size());
        for (String post : posts) {
            String html = Markdown.html(post);

            // no accidental emphasis, heading, list or code: the same paragraphs as before Markdown
            assertFalse(html.matches("(?s).*<(em|strong|h\\d|ul|ol|li|code|pre|blockquote)>.*"), html);
            // seed-dev.sql escapes the one asterisk that would start emphasis
            assertEquals(TextFormat.paragraphs(post.replace("\\*", "*")).replace("&#39;", "'").replace("&#34;", "&quot;")
                    + "\n", html);
        }
    }
}
