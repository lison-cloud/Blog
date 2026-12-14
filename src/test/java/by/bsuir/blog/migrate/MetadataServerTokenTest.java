package by.bsuir.blog.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * The token fetch against a local stand-in for the metadata server, which answers like Google's: 403
 * without {@code Metadata-Flavor: Google}, else the queued answers in turn.
 */
class MetadataServerTokenTest {

    private static final String TOKEN_PATH = "/computeMetadata/v1/instance/service-accounts/default/token";
    private static final String ANSWER = "{\"access_token\":\"ya29.test-token\",\"expires_in\":3599,"
            + "\"token_type\":\"Bearer\"}";

    private HttpServer server;
    private final Deque<int[]> statuses = new ArrayDeque<>();
    private final Deque<String> bodies = new ArrayDeque<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.server.createContext("/", this::answer);
        this.server.start();
    }

    @AfterEach
    void stop() {
        this.server.stop(0);
    }

    private synchronized void answer(HttpExchange exchange) throws IOException {
        this.requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                + exchange.getRequestHeaders().getFirst("Metadata-Flavor"));
        int status;
        String body;
        if (!"Google".equals(exchange.getRequestHeaders().getFirst("Metadata-Flavor"))) {
            status = 403;
            body = "Missing Metadata-Flavor:Google header.";
        } else if (this.statuses.isEmpty()) {
            status = 200;
            body = ANSWER;
        } else {
            status = this.statuses.poll()[0];
            body = this.bodies.poll();
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void queue(int status, String body) {
        this.statuses.add(new int[] { status });
        this.bodies.add(body);
    }

    private MetadataServerToken token() {
        URI uri = URI.create("http://127.0.0.1:" + this.server.getAddress().getPort() + TOKEN_PATH);
        return new MetadataServerToken(uri, Duration.ofSeconds(2), 3, Duration.ofMillis(10));
    }

    @Test
    void testTheTokenIsReadWithTheHeader() throws MigrationException {
        assertEquals("ya29.test-token", token().fetch());
        assertEquals(List.of("GET " + TOKEN_PATH + " Google"), this.requests);
    }

    @Test
    void testAServerErrorIsTriedAgain() throws MigrationException {
        queue(503, "busy");
        queue(500, "busy");
        assertEquals("ya29.test-token", token().fetch());
        assertEquals(3, this.requests.size());
    }

    @Test
    void testItGivesUpAfterTheAttempts() {
        for (int i = 0; i < 3; i++) {
            queue(503, "busy");
        }
        MigrationException e = assertThrows(MigrationException.class, () -> token().fetch());
        assertTrue(e.getMessage().startsWith("no token from the metadata server"), e.getMessage());
        assertTrue(e.getMessage().endsWith("answered 503"), e.getMessage());
        assertEquals(3, this.requests.size());
    }

    @Test
    void testARefusalIsNotTriedAgain() {
        queue(404, "Not Found");
        MigrationException e = assertThrows(MigrationException.class, () -> token().fetch());
        assertTrue(e.getMessage().endsWith("answered 404 instead of a token: does the runner run as a service account?"),
                e.getMessage());
        assertEquals(1, this.requests.size());
    }

    @Test
    void testAnAnswerWithoutATokenIsRefused() {
        queue(200, "{\"error\":\"no service account\"}");
        MigrationException e = assertThrows(MigrationException.class, () -> token().fetch());
        assertTrue(e.getMessage().endsWith("answered without an access_token"), e.getMessage());
    }

    @Test
    void testAnAnswerThatIsNoJsonIsRefusedWithoutItsText() {
        queue(200, "access_token=ya29.leaked");
        MigrationException e = assertThrows(MigrationException.class, () -> token().fetch());
        assertTrue(e.getMessage().contains("answered something else than JSON"), e.getMessage());
        assertFalse(e.getMessage().contains("ya29"), e.getMessage());
    }

    @Test
    void testAServerThatIsNotThereFailsAfterTheAttempts() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        MetadataServerToken token = new MetadataServerToken(URI.create("http://127.0.0.1:" + port + TOKEN_PATH),
                Duration.ofSeconds(1), 2, Duration.ofMillis(10));
        MigrationException e = assertThrows(MigrationException.class, token::fetch);
        assertTrue(e.getMessage().startsWith("no token from the metadata server: cannot reach"), e.getMessage());
    }

    @Test
    void testAServerThatDoesNotAnswerTimesOut() throws IOException {
        // accepts the connection, never answers
        try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            MetadataServerToken token = new MetadataServerToken(
                    URI.create("http://127.0.0.1:" + silent.getLocalPort() + TOKEN_PATH), Duration.ofMillis(300), 1,
                    Duration.ZERO);
            long start = System.nanoTime();
            MigrationException e = assertThrows(MigrationException.class, token::fetch);
            assertTrue(e.getMessage().contains("cannot reach"), e.getMessage());
            assertTrue(System.nanoTime() - start < Duration.ofSeconds(5).toNanos());
        }
    }

}
