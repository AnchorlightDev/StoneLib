package dev.anchorlight.stonelib.mcp;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Puts an {@link McpServer} on a JDK {@code HttpServer} path, as the MCP "Streamable HTTP"
 * transport with plain JSON replies (no event streams, no sessions).
 *
 * <pre>{@code
 * McpHttpHandler handler = McpHttpHandler.builder(mcp)
 *         .enabledWhen(config::isMcpEnabled)
 *         .apiKey(config::getMcpApiKey)
 *         .build();
 * server.createContext("/mcp", handler);
 * }</pre>
 *
 * <p>Every request must carry {@code Authorization: Bearer <key>}; the key is compared in constant
 * time. Requests that carry an {@code Origin} header are refused unless the origin is allowed, which
 * stops a web page in someone's browser from reaching a server on their network (DNS rebinding).
 * MCP clients such as Claude Code send no {@code Origin}.
 */
public final class McpHttpHandler implements HttpHandler {

    private final McpServer server;
    private final BooleanSupplier enabled;
    private final Supplier<String> apiKey;
    private final Supplier<? extends Collection<String>> allowedOrigins;
    private final int maxBodyBytes;

    private McpHttpHandler(Builder b) {
        this.server = b.server;
        this.enabled = b.enabled;
        this.apiKey = b.apiKey;
        this.allowedOrigins = b.allowedOrigins;
        this.maxBodyBytes = b.maxBodyBytes;
    }

    public static Builder builder(McpServer server) {
        return new Builder(server);
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            respond(ex);
        } finally {
            ex.close();
        }
    }

    private void respond(HttpExchange ex) throws IOException {
        if (!enabled.getAsBoolean()) {
            send(ex, 404, error("MCP is turned off on this server."));
            return;
        }
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin != null && !isAllowedOrigin(origin)) {
            send(ex, 403, error("Requests from web pages are not allowed."));
            return;
        }
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        if (!"POST".equals(method)) {
            // No server-to-client stream (GET) and no sessions to end (DELETE).
            ex.getResponseHeaders().set("Allow", "POST");
            send(ex, 405, error("Use POST."));
            return;
        }
        String key = apiKey.get();
        if (key == null || key.isBlank()) {
            send(ex, 503, error("MCP has no API key set, so it cannot be used yet."));
            return;
        }
        if (!keyMatches(key, bearer(ex))) {
            ex.getResponseHeaders().set("WWW-Authenticate", "Bearer");
            send(ex, 401, error("Missing or wrong API key."));
            return;
        }
        String version = ex.getRequestHeaders().getFirst("MCP-Protocol-Version");
        if (version != null && !McpServer.PROTOCOL_VERSIONS.contains(version.trim())) {
            send(ex, 400, error("Unsupported MCP-Protocol-Version: " + version));
            return;
        }

        byte[] body = readLimited(ex.getRequestBody(), maxBodyBytes);
        if (body == null) {
            send(ex, 413, error("The request is too large."));
            return;
        }
        String reply = server.handle(new String(body, StandardCharsets.UTF_8));
        if (reply == null) {
            ex.sendResponseHeaders(202, -1);
            return;
        }
        send(ex, 200, reply);
    }

    private boolean isAllowedOrigin(String origin) {
        Collection<String> allowed = allowedOrigins.get();
        if (allowed == null) return false;
        for (String a : allowed) {
            if (a != null && a.trim().equalsIgnoreCase(origin.trim())) return true;
        }
        return false;
    }

    private static String bearer(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth == null) return null;
        auth = auth.trim();
        return auth.regionMatches(true, 0, "Bearer ", 0, 7) ? auth.substring(7).trim() : null;
    }

    /** Constant-time comparison, so response timing cannot be used to guess the key. */
    static boolean keyMatches(String expected, String supplied) {
        if (expected == null || supplied == null) return false;
        return MessageDigest.isEqual(expected.trim().getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    /** The whole body, or null if it is longer than {@code limit}. */
    private static byte[] readLimited(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            if (out.size() + n > limit) return null;
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String error(String message) {
        return McpServer.error(null, McpServer.INVALID_REQUEST, message).toString();
    }

    private static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
    }

    public static final class Builder {
        private final McpServer server;
        private BooleanSupplier enabled = () -> true;
        private Supplier<String> apiKey = () -> null;
        private Supplier<? extends Collection<String>> allowedOrigins = List::of;
        private int maxBodyBytes = 1024 * 1024;

        private Builder(McpServer server) {
            this.server = Objects.requireNonNull(server, "server");
        }

        /** While this returns false every request gets 404. Checked on every request. */
        public Builder enabledWhen(BooleanSupplier enabled) {
            this.enabled = Objects.requireNonNull(enabled, "enabled");
            return this;
        }

        /** The key clients send as a bearer token. A blank key refuses every request. Read per request. */
        public Builder apiKey(Supplier<String> apiKey) {
            this.apiKey = Objects.requireNonNull(apiKey, "apiKey");
            return this;
        }

        /** Browser origins allowed to call, such as {@code https://example.org}. Default: none. */
        public Builder allowedOrigins(Supplier<? extends Collection<String>> allowedOrigins) {
            this.allowedOrigins = Objects.requireNonNull(allowedOrigins, "allowedOrigins");
            return this;
        }

        /** The largest request body accepted. Default 1 MiB. */
        public Builder maxBodyBytes(int maxBodyBytes) {
            if (maxBodyBytes < 1024) throw new IllegalArgumentException("maxBodyBytes must be at least 1024");
            this.maxBodyBytes = maxBodyBytes;
            return this;
        }

        public McpHttpHandler build() {
            return new McpHttpHandler(this);
        }
    }
}
