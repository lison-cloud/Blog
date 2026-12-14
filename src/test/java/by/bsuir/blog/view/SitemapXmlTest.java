package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import by.bsuir.blog.dto.CategoryCount;
import by.bsuir.blog.dto.MonthCount;
import by.bsuir.blog.dto.Sitemap;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.dto.TagCount;

class SitemapXmlTest {

    private static final String BASE = "https://blog.example.com/blog";
    private static final String NS = "http://www.sitemaps.org/schemas/sitemap/0.9";

    private static Document parse(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static Timestamp at(String instant) {
        return Timestamp.from(Instant.parse(instant));
    }

    private static CategoryCount category(String slug) {
        CategoryCount category = new CategoryCount();
        category.setSlug(slug);
        return category;
    }

    private static TagCount tag(String title) {
        TagCount tag = new TagCount();
        tag.setTitle(title);
        return tag;
    }

    private static MonthCount month(int year, int month) {
        MonthCount count = new MonthCount();
        count.setYear(year);
        count.setMonth(month);
        return count;
    }

    /** The loc and lastmod ("" if none) of every url, in order */
    private static List<String> urls(Document document) {
        List<String> urls = new ArrayList<>();
        NodeList nodes = document.getElementsByTagNameNS(NS, "url");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element url = (Element) nodes.item(i);
            NodeList lastmod = url.getElementsByTagNameNS(NS, "lastmod");
            urls.add(url.getElementsByTagNameNS(NS, "loc").item(0).getTextContent()
                    + (lastmod.getLength() == 0 ? "" : " " + lastmod.item(0).getTextContent()));
        }
        return urls;
    }

    @Test
    void testIsAWellFormedUrlsetOfTheReadingPagesInOrder() throws Exception {
        Sitemap sitemap = new Sitemap(
                Arrays.asList(new SitemapPost("newest", at("2022-01-01T11:43:00.600Z")),
                        new SitemapPost("пул", at("2021-01-07T14:00:00Z"))),
                Arrays.asList(category("develop")), Arrays.asList(tag("C# & .NET"), tag("CI/CD")),
                Arrays.asList(month(2022, 1), month(2021, 12)));

        Document document = parse(SitemapXml.of(BASE, sitemap));

        assertEquals(NS, document.getDocumentElement().getNamespaceURI());
        assertEquals("urlset", document.getDocumentElement().getLocalName());
        assertEquals(Arrays.asList(
                BASE + "/ 2022-01-01T11:43:00Z",
                BASE + "/tags",
                BASE + "/about",
                BASE + "/category/develop",
                BASE + "/tag/C%23%20%26%20.NET",
                BASE + "/tag/CI/CD",
                BASE + "/archive/2022/01",
                BASE + "/archive/2021/12",
                BASE + "/post/newest 2022-01-01T11:43:00Z",
                BASE + "/post/%D0%BF%D1%83%D0%BB 2021-01-07T14:00:00Z"), urls(document));
    }

    @Test
    void testAnEmptyBlogListsItsFixedPages() throws Exception {
        Sitemap empty = new Sitemap(Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList());

        assertEquals(Arrays.asList(BASE + "/", BASE + "/tags", BASE + "/about"),
                urls(parse(SitemapXml.of(BASE, empty))));
    }

    @Test
    void testAddressesAreEscapedForXml() throws Exception {
        // a value that cannot be a path keeps the controller's address, whose & must be escaped
        Sitemap sitemap = new Sitemap(Arrays.asList(new SitemapPost("a/b", at("2022-01-01T00:00:00Z"))),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());

        String xml = SitemapXml.of(BASE, sitemap);

        assertTrue(xml.contains("<loc>" + BASE + "/controller?action=postDetail&amp;postSlug=a%2Fb</loc>"), xml);
        assertEquals(4, urls(parse(xml)).size());
    }

    @Test
    void testAtMostFiftyThousandAddressesAreListed() throws Exception {
        List<SitemapPost> posts = new ArrayList<>();
        for (int i = 0; i < SitemapXml.MAX_URLS; i++) {
            posts.add(new SitemapPost("p" + i, at("2022-01-01T00:00:00Z")));
        }
        Sitemap sitemap = new Sitemap(posts, Collections.emptyList(), Collections.emptyList(), Collections.emptyList());

        assertEquals(SitemapXml.MAX_URLS, urls(parse(SitemapXml.of(BASE, sitemap))).size());
    }
}
