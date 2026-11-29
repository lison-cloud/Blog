package by.bsuir.blog.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;

import org.junit.jupiter.api.Test;

class EncodingFilterTest {

    /** Calls made on the fake request, response and chain, in order */
    private final List<String> calls = new ArrayList<>();

    private ServletRequest request(String characterEncoding) {
        return (ServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ServletRequest.class }, (proxy, method, args) -> {
                    switch (method.getName()) {
                    case "getCharacterEncoding":
                        return characterEncoding;
                    case "setCharacterEncoding":
                        this.calls.add("request.setCharacterEncoding(" + args[0] + ")");
                        return null;
                    default:
                        throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private ServletResponse response() {
        return (ServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ServletResponse.class }, (proxy, method, args) -> {
                    if ("setCharacterEncoding".equals(method.getName())) {
                        this.calls.add("response.setCharacterEncoding(" + args[0] + ")");
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private FilterChain chain(ServletRequest expectedRequest, ServletResponse expectedResponse) {
        return (request, response) -> {
            assertSame(expectedRequest, request);
            assertSame(expectedResponse, response);
            this.calls.add("chain.doFilter");
        };
    }

    @Test
    void testSetsUtf8BeforeTheRestOfTheChainRuns() throws Exception {
        ServletRequest request = request(null);
        ServletResponse response = response();

        new EncodingFilter().doFilter(request, response, chain(request, response));

        assertEquals(Arrays.asList("request.setCharacterEncoding(UTF-8)", "response.setCharacterEncoding(UTF-8)",
                "chain.doFilter"), this.calls);
    }

    @Test
    void testKeepsACharsetTheClientNamed() throws Exception {
        ServletRequest request = request("ISO-8859-1");
        ServletResponse response = response();

        new EncodingFilter().doFilter(request, response, chain(request, response));

        assertEquals(Arrays.asList("response.setCharacterEncoding(UTF-8)", "chain.doFilter"), this.calls);
    }

}
