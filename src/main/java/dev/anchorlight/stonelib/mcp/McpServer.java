package dev.anchorlight.stonelib.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A Model Context Protocol server that offers tools, independent of how messages arrive.
 *
 * <p>It speaks JSON-RPC 2.0: {@link #handle(String)} takes one request body and returns the reply
 * body, or null when the body held only notifications and needs no reply. {@link McpHttpHandler}
 * puts it on an HTTP endpoint. It is stateless: there are no sessions, subscriptions or
 * server-to-client requests, so any number of clients can call it at once.
 *
 * <pre>{@code
 * McpServer mcp = McpServer.builder("gracewave", "1.2.0")
 *         .title("Gracewave")
 *         .instructions("Tools for planning and running a church service in Minecraft.")
 *         .listener((tool, ok, millis) -> logger.info("[MCP] " + tool + (ok ? " ok" : " failed")))
 *         .build();
 * mcp.register(nextTool);
 * }</pre>
 */
public final class McpServer {

    /** Protocol versions this server speaks, newest first. */
    public static final List<String> PROTOCOL_VERSIONS =
            List.of("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05");

    static final int PARSE_ERROR = -32700;
    static final int INVALID_REQUEST = -32600;
    static final int METHOD_NOT_FOUND = -32601;
    static final int INVALID_PARAMS = -32602;
    static final int INTERNAL_ERROR = -32603;

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** Told about every tool call, for audit logs. */
    @FunctionalInterface
    public interface CallListener {
        void called(String tool, boolean ok, long millis);
    }

    private final String name;
    private final String version;
    private final String title;
    private final String instructions;
    private final CallListener listener;
    private final Logger logger;
    private final Map<String, McpTool> tools = new LinkedHashMap<>();

    private McpServer(Builder b) {
        this.name = b.name;
        this.version = b.version;
        this.title = b.title;
        this.instructions = b.instructions;
        this.listener = b.listener;
        this.logger = b.logger;
    }

    public static Builder builder(String name, String version) {
        return new Builder(name, version);
    }

    /** Adds a tool. A tool with the same name replaces the earlier one. */
    public synchronized McpServer register(McpTool tool) {
        tools.put(tool.name(), Objects.requireNonNull(tool, "tool"));
        return this;
    }

    public McpServer registerAll(Collection<McpTool> list) {
        list.forEach(this::register);
        return this;
    }

    /** The tools offered right now, in the order they were registered. */
    public synchronized List<McpTool> availableTools() {
        List<McpTool> out = new ArrayList<>();
        for (McpTool t : tools.values()) {
            if (t.isAvailable()) out.add(t);
        }
        return out;
    }

    private synchronized McpTool tool(String toolName) {
        McpTool t = tools.get(toolName);
        return t != null && t.isAvailable() ? t : null;
    }

    /**
     * Handles one message body: a request, a notification, or a batch of them.
     *
     * @return the reply body, or null when nothing needs a reply (only notifications or responses)
     */
    public String handle(String body) {
        JsonElement message;
        try {
            message = JsonParser.parseString(body == null ? "" : body);
        } catch (JsonParseException e) {
            return GSON.toJson(error(null, PARSE_ERROR, "The body is not valid JSON."));
        }
        if (message.isJsonArray()) {
            JsonArray replies = new JsonArray();
            for (JsonElement item : message.getAsJsonArray()) {
                JsonObject reply = handleOne(item);
                if (reply != null) replies.add(reply);
            }
            if (message.getAsJsonArray().isEmpty()) {
                return GSON.toJson(error(null, INVALID_REQUEST, "Empty batch."));
            }
            return replies.isEmpty() ? null : GSON.toJson(replies);
        }
        JsonObject reply = handleOne(message);
        return reply == null ? null : GSON.toJson(reply);
    }

    private JsonObject handleOne(JsonElement element) {
        if (!element.isJsonObject()) {
            return error(null, INVALID_REQUEST, "Each message must be a JSON object.");
        }
        JsonObject msg = element.getAsJsonObject();
        JsonElement id = msg.get("id");
        boolean hasId = id != null && !id.isJsonNull();
        if (!msg.has("method")) {
            // A response to a request we never sent, or junk. Responses need no reply.
            return hasId && !msg.has("result") && !msg.has("error")
                    ? error(id, INVALID_REQUEST, "Missing method.") : null;
        }
        String method = msg.get("method").isJsonPrimitive() ? msg.get("method").getAsString() : "";
        JsonObject params = msg.has("params") && msg.get("params").isJsonObject()
                ? msg.getAsJsonObject("params") : new JsonObject();

        if (!hasId) {
            // Notifications (initialized, cancelled, ...) need no reply and change nothing here.
            return null;
        }
        try {
            return switch (method) {
                case "initialize" -> result(id, initialize(params));
                case "ping" -> result(id, new JsonObject());
                case "tools/list" -> result(id, listTools());
                case "tools/call" -> callTool(id, params);
                default -> error(id, METHOD_NOT_FOUND, "Unknown method: " + method);
            };
        } catch (RuntimeException e) {
            logger.log(Level.WARNING, "MCP request " + method + " failed", e);
            return error(id, INTERNAL_ERROR, "The server could not handle that request.");
        }
    }

    private JsonObject initialize(JsonObject params) {
        String requested = params.has("protocolVersion") && params.get("protocolVersion").isJsonPrimitive()
                ? params.get("protocolVersion").getAsString() : null;
        String agreed = PROTOCOL_VERSIONS.contains(requested) ? requested : PROTOCOL_VERSIONS.get(0);

        JsonObject out = new JsonObject();
        out.addProperty("protocolVersion", agreed);
        JsonObject capabilities = new JsonObject();
        JsonObject toolCaps = new JsonObject();
        toolCaps.addProperty("listChanged", false);
        capabilities.add("tools", toolCaps);
        out.add("capabilities", capabilities);
        JsonObject info = new JsonObject();
        info.addProperty("name", name);
        if (title != null) info.addProperty("title", title);
        info.addProperty("version", version);
        out.add("serverInfo", info);
        if (instructions != null) out.addProperty("instructions", instructions);
        return out;
    }

    private JsonObject listTools() {
        JsonArray list = new JsonArray();
        for (McpTool t : availableTools()) list.add(t.toJson());
        JsonObject out = new JsonObject();
        out.add("tools", list);
        return out;
    }

    private JsonObject callTool(JsonElement id, JsonObject params) {
        String toolName = params.has("name") && params.get("name").isJsonPrimitive()
                ? params.get("name").getAsString() : null;
        if (toolName == null) {
            return error(id, INVALID_PARAMS, "Missing tool name.");
        }
        McpTool t = tool(toolName);
        if (t == null) {
            return error(id, INVALID_PARAMS, "Unknown tool: " + toolName);
        }
        JsonElement rawArgs = params.get("arguments");
        if (rawArgs != null && !rawArgs.isJsonNull() && !rawArgs.isJsonObject()) {
            return error(id, INVALID_PARAMS, "Tool arguments must be an object.");
        }
        McpArgs args = new McpArgs(rawArgs != null && rawArgs.isJsonObject() ? rawArgs.getAsJsonObject() : null);

        long started = System.nanoTime();
        McpResult r;
        try {
            r = t.call(args);
            if (r == null) r = McpResult.text("Done.");
        } catch (McpToolException e) {
            r = McpResult.error(e.getMessage());
        } catch (Exception e) {
            logger.log(Level.WARNING, "MCP tool " + toolName + " failed", e);
            r = McpResult.error("The tool failed: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
        long millis = (System.nanoTime() - started) / 1_000_000;
        try {
            listener.called(toolName, !r.isError(), millis);
        } catch (RuntimeException e) {
            logger.log(Level.FINE, "MCP call listener failed", e);
        }
        return result(id, r.toJson());
    }

    private static JsonObject result(JsonElement id, JsonObject result) {
        JsonObject out = new JsonObject();
        out.addProperty("jsonrpc", "2.0");
        out.add("id", id);
        out.add("result", result);
        return out;
    }

    static JsonObject error(JsonElement id, int code, String message) {
        JsonObject out = new JsonObject();
        out.addProperty("jsonrpc", "2.0");
        out.add("id", id == null ? com.google.gson.JsonNull.INSTANCE : id);
        JsonObject err = new JsonObject();
        err.addProperty("code", code);
        err.addProperty("message", message);
        out.add("error", err);
        return out;
    }

    public static final class Builder {
        private final String name;
        private final String version;
        private String title;
        private String instructions;
        private CallListener listener = (tool, ok, millis) -> { };
        private Logger logger = Logger.getLogger("StoneLib-MCP");

        private Builder(String name, String version) {
            this.name = Objects.requireNonNull(name, "name");
            this.version = Objects.requireNonNull(version, "version");
        }

        /** A human name for the server, shown by clients. */
        public Builder title(String title) {
            this.title = title;
            return this;
        }

        /** Guidance for the model on how to use these tools together. */
        public Builder instructions(String instructions) {
            this.instructions = instructions;
            return this;
        }

        public Builder listener(CallListener listener) {
            this.listener = Objects.requireNonNull(listener, "listener");
            return this;
        }

        public Builder logger(Logger logger) {
            this.logger = Objects.requireNonNull(logger, "logger");
            return this;
        }

        public McpServer build() {
            return new McpServer(this);
        }
    }
}
