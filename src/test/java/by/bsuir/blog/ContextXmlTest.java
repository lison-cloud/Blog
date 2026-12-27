package by.bsuir.blog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Guards Tomcat's settings in {@code META-INF/context.xml}, which only show at run time: without the
 * valve the application writes {@code http://} addresses and a cookie without {@code Secure} behind
 * Cloud Run's proxy, and nothing else would fail. What the valve does with the headers is Tomcat's,
 * and was checked with curl (doc/cloud-plan.md, phase B part 2).
 */
class ContextXmlTest {

    private static final Path CONTEXT_XML = Paths.get("src", "main", "webapp", "META-INF", "context.xml");

    private Element context;

    @BeforeEach
    void setUp() throws Exception {
        assertTrue(Files.isRegularFile(CONTEXT_XML), CONTEXT_XML + " is what the WAR packages as META-INF/context.xml");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document document = factory.newDocumentBuilder().parse(CONTEXT_XML.toFile());
        this.context = document.getDocumentElement();
    }

    private List<Element> children(String name) {
        List<Element> found = new ArrayList<>();
        NodeList nodes = this.context.getElementsByTagName(name);
        for (int i = 0; i < nodes.getLength(); i++) {
            found.add((Element) nodes.item(i));
        }
        return found;
    }

    private Element only(String name, String className) {
        List<Element> elements = children(name);
        elements.removeIf(element -> !className.equals(element.getAttribute("className")));
        assertEquals(1, elements.size(), name + " " + className);
        return elements.get(0);
    }

    @Test
    void testTheRemoteIpValveReadsTheProxysHeaders() {
        assertEquals("Context", this.context.getTagName());
        Element valve = only("Valve", "org.apache.catalina.valves.RemoteIpValve");

        assertEquals("X-Forwarded-For", valve.getAttribute("remoteIpHeader"));
        assertEquals("X-Forwarded-Proto", valve.getAttribute("protocolHeader"));
        assertEquals("https", valve.getAttribute("protocolHeaderHttpsValue"));
    }

    /**
     * The direct peer is trusted by Tomcat's default list (which has Cloud Run's 169.254.0.0/16), and
     * further proxies only from BLOG_TRUSTED_PROXIES, by default none
     */
    @Test
    void testTheValveTrustsOnlyTomcatsDefaultsAndTheConfiguredProxies() {
        Element valve = only("Valve", "org.apache.catalina.valves.RemoteIpValve");

        assertFalse(valve.hasAttribute("internalProxies"), "Tomcat's default list, not a copy of it");
        assertEquals("${BLOG_TRUSTED_PROXIES:-}", valve.getAttribute("trustedProxies"));
        // the host and port come from the request: no header may replace the host
        assertFalse(valve.hasAttribute("hostHeader"));
        assertFalse(valve.hasAttribute("portHeader"));
    }

    @Test
    void testTomcatsOwnCookiesAreSameSiteLax() {
        Element processor = only("CookieProcessor", "org.apache.tomcat.util.http.Rfc6265CookieProcessor");

        assertEquals("lax", processor.getAttribute("sameSiteCookies"));
    }
}
