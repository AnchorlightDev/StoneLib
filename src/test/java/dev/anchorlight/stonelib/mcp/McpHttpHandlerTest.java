package dev.anchorlight.stonelib.mcp;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class McpHttpHandlerTest {

    private static final String PING = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}";

    private final AtomicReference<String> key = new AtomicReference<>("secret-key");
    private final AtomicBoolean enabled = new AtomicBoolean(true);
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer http;
    private URI uri;

    @BeforeEach
    void start() throws Exception {
        McpServer server = McpServer.builder("test", "1.0.0").build();
        http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/mcp", McpHttpHandler.builder(server)
                .enabledWhen(enabled::get)
                .apiKey(key::get)
                .allowedOrigins(() -> List.of("https://allowed.example"))
                .maxBodyBytes(2048)
                .build());
        http.start();
        uri = URI.create("http://127.0.0.1:" + http.getAddress().getPort() + "/mcp");
    }

    @AfterEach
    void stop() {
        http.stop(0);
    }

    private HttpResponse<String> post(String body, String... headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (headers.length > 0) b.headers(headers);
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aRightKeyGetsAReply() throws Exception {
        HttpResponse<String> r = post(PING, "Authorization", "Bearer secret-key");
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("\"result\""));
    }

    @Test
    void aMissingOrWrongKeyIsRefused() throws Exception {
        assertEquals(401, post(PING).statusCode());
        assertEquals(401, post(PING, "Authorization", "Bearer nope").statusCode());
    }

    @Test
    void noKeySetRefusesEveryone() throws Exception {
        key.set("");
        assertEquals(503, post(PING, "Authorization", "Bearer ").statusCode());
    }

    @Test
    void switchedOffIsNotFound() throws Exception {
        enabled.set(false);
        assertEquals(404, post(PING, "Authorization", "Bearer secret-key").statusCode());
    }

    @Test
    void browserOriginsAreRefusedUnlessAllowed() throws Exception {
        assertEquals(403, post(PING, "Authorization", "Bearer secret-key", "Origin", "https://evil.example").statusCode());
        assertEquals(200, post(PING, "Authorization", "Bearer secret-key", "Origin", "https://allowed.example").statusCode());
    }

    @Test
    void notificationsGet202() throws Exception {
        HttpResponse<String> r = post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}",
                "Authorization", "Bearer secret-key");
        assertEquals(202, r.statusCode());
    }

    @Test
    void getIsNotAllowed() throws Exception {
        HttpResponse<String> r = client.send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(405, r.statusCode());
    }

    @Test
    void anUnsupportedProtocolVersionIsRefused() throws Exception {
        assertEquals(400, post(PING, "Authorization", "Bearer secret-key", "MCP-Protocol-Version", "1999-01-01").statusCode());
        assertEquals(200, post(PING, "Authorization", "Bearer secret-key", "MCP-Protocol-Version", "2025-06-18").statusCode());
    }

    @Test
    void largeBodiesAreRefused() throws Exception {
        assertEquals(413, post("x".repeat(4096), "Authorization", "Bearer secret-key").statusCode());
    }
}
