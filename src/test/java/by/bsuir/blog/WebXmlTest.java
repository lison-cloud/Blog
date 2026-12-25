package by.bsuir.blog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import by.bsuir.blog.controller.HealthServlet;
import by.bsuir.blog.filter.EncodingFilter;
import by.bsuir.blog.filter.SecurityHeadersFilter;
import by.bsuir.blog.filter.StaticCacheFilter;
import by.bsuir.blog.routing.Routes;

/**
 * Guards the mappings of web.xml that only show at run time: the order of the first filters, the
 * dispatches the security headers cover, the paths the static cache covers, and the health checks'
 * paths, which no other servlet or session filter may catch. What Tomcat then sends was checked with
 * curl (doc/cloud-plan.md, phase B parts 5 to 7).
 */
class WebXmlTest {

    private static final Path WEB_XML = Paths.get("src", "main", "webapp", "WEB-INF", "web.xml");

    private Element webApp;

    @BeforeEach
    void setUp() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        this.webApp = factory.newDocumentBuilder().parse(WEB_XML.toFile()).getDocumentElement();
    }

    private static List<Element> children(Element parent, String name) {
        List<Element> found = new ArrayList<>();
        NodeList nodes = parent.getElementsByTagName(name);
        for (int i = 0; i < nodes.getLength(); i++) {
            found.add((Element) nodes.item(i));
        }
        return found;
    }

    private static List<String> texts(Element parent, String name) {
        List<String> texts = new ArrayList<>();
        for (Element element : children(parent, name)) {
            texts.add(element.getTextContent().trim());
        }
        return texts;
    }

    private static String text(Element parent, String name) {
        return texts(parent, name).get(0);
    }

    /** The filter-mapping elements, in order (the order the filters run in) */
    private List<Element> filterMappings() {
        return children(this.webApp, "filter-mapping");
    }

    private List<Element> mappingsOf(String filterName) {
        List<Element> mappings = filterMappings();
        mappings.removeIf(mapping -> !filterName.equals(text(mapping, "filter-name")));
        return mappings;
    }

    private String classOfFilter(String filterName) {
        for (Element filter : children(this.webApp, "filter")) {
            if (filterName.equals(text(filter, "filter-name"))) {
                return text(filter, "filter-class");
            }
        }
        throw new AssertionError("no filter " + filterName);
    }

    @Test
    void testEncodingFilterRunsFirstAndTheSecurityHeadersSecondOnRequestsAndErrorPages() {
        List<Element> mappings = filterMappings();
        assertEquals("encodingFilter", text(mappings.get(0), "filter-name"));
        assertEquals(EncodingFilter.class.getName(), classOfFilter("encodingFilter"));
        assertEquals("securityHeadersFilter", text(mappings.get(1), "filter-name"));
        assertEquals(SecurityHeadersFilter.class.getName(), classOfFilter("securityHeadersFilter"));

        List<Element> headers = mappingsOf("securityHeadersFilter");
        assertEquals(1, headers.size());
        assertEquals(Arrays.asList("/*"), texts(headers.get(0), "url-pattern"));
        assertEquals(Arrays.asList("REQUEST", "ERROR"), texts(headers.get(0), "dispatcher"));
        assertTrue(texts(headers.get(0), "servlet-name").isEmpty());
    }

    @Test
    void testTheStaticCacheCoversTheStaticFilesOnly() {
        assertEquals(StaticCacheFilter.class.getName(), classOfFilter("staticCacheFilter"));
        List<Element> cache = mappingsOf("staticCacheFilter");
        assertEquals(1, cache.size());
        assertEquals(Arrays.asList("/css/*", "/js/*", "/fonts/*"), texts(cache.get(0), "url-pattern"));
        assertTrue(texts(cache.get(0), "servlet-name").isEmpty());
        // REQUEST only: an error page is never cached
        assertTrue(texts(cache.get(0), "dispatcher").isEmpty());
    }

    @Test
    void testTheHealthChecksHaveTheirOwnServletAndNoSessionOrLocaleFilter() {
        String servletName = null;
        for (Element servlet : children(this.webApp, "servlet")) {
            if (HealthServlet.class.getName().equals(text(servlet, "servlet-class"))) {
                servletName = text(servlet, "servlet-name");
            }
        }
        assertTrue(servletName != null, "HealthServlet is declared");
        List<String> patterns = new ArrayList<>();
        for (Element mapping : children(this.webApp, "servlet-mapping")) {
            if (servletName.equals(text(mapping, "servlet-name"))) {
                patterns.addAll(texts(mapping, "url-pattern"));
            } else {
                for (String pattern : texts(mapping, "url-pattern")) {
                    assertFalse(pattern.startsWith("/health") || pattern.equals("/*"),
                            "another servlet catches the health checks: " + pattern);
                }
            }
        }
        assertEquals(Arrays.asList(HealthServlet.LIVE, HealthServlet.READY), patterns);
        assertTrue(HealthServlet.LIVE.startsWith(Routes.HEALTH) && HealthServlet.READY.startsWith(Routes.HEALTH));

        for (String filter : new String[] { "sessionFilter", "localeFilter" }) {
            for (Element mapping : mappingsOf(filter)) {
                List<String> dispatchers = texts(mapping, "dispatcher");
                boolean onRequests = dispatchers.isEmpty() || dispatchers.contains("REQUEST");
                assertFalse(onRequests && texts(mapping, "url-pattern").contains("/*"), filter + " on every request");
                assertFalse(texts(mapping, "servlet-name").contains(servletName), filter + " on the health checks");
            }
        }
    }
}
