package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Post;

class RssFeedTest {

    private static final String BASE = "https://blog.example.com/blog";

    private static Post post(String title, String slug, String content, String publishedAt) {
        Post post = new Post();
        post.setTitle(title);
        post.setSlug(slug);
        post.setContent(content);
        post.setPublished(true);
        post.setPublishedAt(Timestamp.from(Instant.parse(publishedAt)));
        Category category = new Category();
        category.setTitleEn("Development");
        category.setTitleRu("Разработка");
        post.setCategory(category);
        return post;
    }

    /** The document parsed by a strict XML parser, which throws on anything that is not well-formed */
    private static Document parse(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setErrorHandler(null);
        return builder.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static String text(Element parent, String name) {
        return parent.getElementsByTagName(name).item(0).getTextContent();
    }

    private static String feed(Post... posts) {
        return RssFeed.of(BASE, "/feed.xml", "Blog", "The newest posts", "en", "Posts are under CC BY 4.0 & more", Arrays.asList(posts));
    }

    @Test
    void testIsAWellFormedRss20ChannelWithItsItems() throws Exception {
        Document doc = parse(feed(post("First", "first", "Body", "2026-11-25T14:03:00Z"),
                post("Second", "second", "Body", "2026-11-24T09:00:00Z")));

        Element rss = doc.getDocumentElement();
        assertEquals("rss", rss.getTagName());
        assertEquals("2.0", rss.getAttribute("version"));
        Element channel = (Element) rss.getElementsByTagName("channel").item(0);
        assertEquals("Blog", text(channel, "title"));
        assertEquals(BASE + "/", text(channel, "link"));
        assertEquals("The newest posts", text(channel, "description"));
        assertEquals("en", text(channel, "language"));
        assertEquals("Posts are under CC BY 4.0 & more", text(channel, "copyright"));
        Element self = (Element) doc.getElementsByTagNameNS("http://www.w3.org/2005/Atom", "link").item(0);
        assertEquals(BASE + "/feed.xml", self.getAttribute("href"));
        assertEquals("self", self.getAttribute("rel"));
        NodeList items = doc.getElementsByTagName("item");
        assertEquals(2, items.getLength());
        assertEquals("First", text((Element) items.item(0), "title"));
    }

    @Test
    void testItemsHaveAbsoluteLinksAndPermalinkGuids() throws Exception {
        Element item = (Element) parse(feed(post("Пулы", "puly-soedineniy", "x", "2026-11-25T14:03:00Z")))
                .getElementsByTagName("item").item(0);

        String link = BASE + "/post/puly-soedineniy";
        assertEquals(link, text(item, "link"));
        assertEquals(link, text(item, "guid"));
        assertEquals("true", ((Element) item.getElementsByTagName("guid").item(0)).getAttribute("isPermaLink"));
        assertEquals("Development", text(item, "category"));
    }

    @Test
    void testTheCategoryIsInEnglishAlsoInARussianFeed() throws Exception {
        Element item = (Element) parse(RssFeed.of(BASE, "/feed.xml", "Блог", "d", "ru", "c",
                Arrays.asList(post("Пулы", "puly", "x", "2026-11-25T14:03:00Z")))).getElementsByTagName("item").item(0);

        assertEquals("Development", text(item, "category"));
    }

    @Test
    void testDatesAreRfc822InUtc() throws Exception {
        Document doc = parse(feed(post("First", "first", "Body", "2026-11-05T14:03:09Z")));

        String date = text((Element) doc.getElementsByTagName("item").item(0), "pubDate");
        assertEquals("Thu, 5 Nov 2026 14:03:09 GMT", date);
        assertEquals(Instant.parse("2026-11-05T14:03:09Z"),
                ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
        assertEquals(date, text(doc.getDocumentElement(), "lastBuildDate"));
        // whatever the JVM's zone
        assertEquals("Tue, 1 Jan 2030 00:30:00 GMT",
                RssFeed.date(Timestamp.from(ZonedDateTime.of(2029, 12, 31, 20, 30, 0, 0, ZoneOffset.ofHours(-4))
                        .toInstant())));
    }

    @Test
    void testTitlesAndTextsAreEscaped() throws Exception {
        String xml = feed(post("Tom & Jerry <b>\"quoted\"</b> it's", "tom", "a < b && c > d", "2026-11-25T14:03:00Z"));

        assertTrue(xml.contains("<title>Tom &amp; Jerry &lt;b&gt;&quot;quoted&quot;&lt;/b&gt; it&apos;s</title>"), xml);
        Element item = (Element) parse(xml).getElementsByTagName("item").item(0);
        assertEquals("Tom & Jerry <b>\"quoted\"</b> it's", text(item, "title"));
        assertEquals("a < b && c > d", text(item, "description"));
    }

    @Test
    void testCyrillicIsKeptAsIs() throws Exception {
        Element item = (Element) parse(feed(post("Японский дизайн — больше", "yaponskiy", "Текст «в кавычках»",
                "2026-11-25T14:03:00Z"))).getElementsByTagName("item").item(0);

        assertEquals("Японский дизайн — больше", text(item, "title"));
        assertEquals("Текст «в кавычках»", text(item, "description"));
    }

    @Test
    void testDescriptionIsAPlainTextExcerptOfTheMarkdown() throws Exception {
        StringBuilder longBody = new StringBuilder("# Heading\n\nSome **bold** text with <script>alert(1)</script> and a [link](https://x.org).\n\n");
        while (longBody.length() < 1000) {
            longBody.append("more words ");
        }
        String xml = feed(post("Long", "long", longBody.toString(), "2026-11-25T14:03:00Z"));
        String description = text((Element) parse(xml).getElementsByTagName("item").item(0), "description");

        assertTrue(description.startsWith("Heading\n\nSome bold text with <script>alert(1)</script> and a link."),
                description);
        assertEquals(RssFeed.EXCERPT_LENGTH, description.length());
        assertTrue(description.endsWith("..."));
        assertFalse(xml.contains("<script"), "escaped in the XML");
    }

    @Test
    void testCharactersXmlForbidsAreLeftOut() throws Exception {
        String xml = feed(post("Bell\u0007 and \u0000null￿", "bell", "tab\tok 😀 lone\uD800 surrogate",
                "2026-11-25T14:03:00Z"));

        Element item = (Element) parse(xml).getElementsByTagName("item").item(0);
        assertEquals("Bell and null", text(item, "title"));
        assertEquals("tab\tok 😀 lone surrogate", text(item, "description"));
    }

    @Test
    void testAnEmptyListIsAChannelWithoutItems() throws Exception {
        Document doc = parse(RssFeed.of(BASE, "/feed.xml", "Blog", "d", "ru", "c", Collections.<Post>emptyList()));

        assertEquals(0, doc.getElementsByTagName("item").getLength());
        assertEquals(0, doc.getElementsByTagName("lastBuildDate").getLength());
        assertEquals("ru", text(doc.getDocumentElement(), "language"));
    }

    @Test
    void testSlugsAreUrlEncodedInLinks() {
        assertEquals(BASE + "/post/a%26b%20c", RssFeed.postUrl(BASE, "a&b c"));
        assertEquals(BASE + "/post/%D0%BF%D1%83%D0%BB", RssFeed.postUrl(BASE, "пул"));
    }
}
