package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.controller.FakeHttpServletRequest;

class SiteUrlTest {

    private static String base(String scheme, String host, int port) {
        return SiteUrl.base(FakeHttpServletRequest.get().server(scheme, host, port).proxy());
    }

    @Test
    void testUsesTheSchemeHostPortAndContextPathOfTheRequest() {
        assertEquals("http://localhost:8080/blog", base("http", "localhost", 8080));
        assertEquals("https://blog.example.com:8443/blog", base("https", "blog.example.com", 8443));
    }

    @Test
    void testLeavesOutTheDefaultPorts() {
        assertEquals("http://blog.example.com/blog", base("http", "blog.example.com", 80));
        assertEquals("https://blog.example.com/blog", base("https", "blog.example.com", 443));
        assertEquals("http://blog.example.com:443/blog", base("http", "blog.example.com", 443));
    }

    @Test
    void testBracketsAnIpv6Host() {
        assertEquals("http://[::1]:8080/blog", base("http", "::1", 8080));
    }
}
