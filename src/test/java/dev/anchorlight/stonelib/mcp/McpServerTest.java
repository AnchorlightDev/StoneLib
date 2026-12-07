package dev.anchorlight.stonelib.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class McpServerTest {

    private final List<String> calls = new ArrayList<>();
    private final AtomicBoolean extraOn = new AtomicBoolean(false);
    private McpServer server;

    @BeforeEach
    void setUp() {
        server = McpServer.builder("test", "1.0.0")
                .title("Test")
                .instructions("Use echo.")
                .listener((tool, ok, millis) -> calls.add(tool + ":" + ok))
                .build();
        server.register(McpTool.builder("echo")
                .description("Echoes its text.")
                .input(McpSchema.object().string("text", "What to echo", true).build())
                .readOnly()
                .handler(args -> McpResult.text(args.string("text")))
                .build());
        server.register(McpTool.builder("data")
                .description("Returns data.")
                .readOnly()
                .handler(args -> McpResult.json(Map.of("count", args.optInt("count", 2))))
                .build());
        server.register(McpTool.builder("boom")
                .description("Always fails.")
                .handler(args -> { throw new IllegalStateException("kaput"); })
                .build());
        server.register(McpTool.builder("extra")
                .description("Only when switched on.")
                .availableWhen(extraOn::get)
                .handler(args -> McpResult.text("on"))
                .build());
    }

    private JsonObject call(String body) {
        String reply = server.handle(body);
        assertNotNull(reply, "expected a reply to " + body);
        return JsonParser.parseString(reply).getAsJsonObject();
    }

    private JsonObject callTool(String name, String args) {
        return call("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tools/call\",\"params\":{\"name\":\"" + name
                + "\",\"arguments\":" + args + "}}").getAsJsonObject("result");
    }

    @Test
    void initializeAgreesOnASupportedVersion() {
        JsonObject r = call("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\"}}")
                .getAsJsonObject("result");
        assertEquals("2025-06-18", r.get("protocolVersion").getAsString());
        assertEquals("test", r.getAsJsonObject("serverInfo").get("name").getAsString());
        assertTrue(r.getAsJsonObject("capabilities").has("tools"));
        assertEquals("Use echo.", r.get("instructions").getAsString());
    }

    @Test
    void initializeOffersTheNewestVersionForAnUnknownOne() {
        JsonObject r = call("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"1999-01-01\"}}")
                .getAsJsonObject("result");
        assertEquals(McpServer.PROTOCOL_VERSIONS.get(0), r.get("protocolVersion").getAsString());
    }

    @Test
    void notificationsGetNoReply() {
        assertNull(server.handle("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"));
    }

    @Test
    void listsOnlyAvailableToolsWithHints() {
        JsonArray tools = call("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}")
                .getAsJsonObject("result").getAsJsonArray("tools");
        assertEquals(3, tools.size());
        JsonObject echo = tools.get(0).getAsJsonObject();
        assertEquals("echo", echo.get("name").getAsString());
        assertTrue(echo.getAsJsonObject("annotations").get("readOnlyHint").getAsBoolean());
        assertEquals("text", echo.getAsJsonObject("inputSchema").getAsJsonArray("required").get(0).getAsString());
        JsonObject boom = tools.get(2).getAsJsonObject();
        assertTrue(boom.getAsJsonObject("annotations").get("destructiveHint").getAsBoolean());

        extraOn.set(true);
        assertEquals(4, call("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}")
                .getAsJsonObject("result").getAsJsonArray("tools").size());
    }

    @Test
    void callsAToolAndReportsIt() {
        JsonObject r = callTool("echo", "{\"text\":\"hello\"}");
        assertEquals("hello", r.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString());
        assertFalse(r.has("isError"));
        assertEquals(List.of("echo:true"), calls);
    }

    @Test
    void jsonResultsCarryStructuredContent() {
        JsonObject r = callTool("data", "{\"count\":\"5\"}");
        assertEquals(5, r.getAsJsonObject("structuredContent").get("count").getAsInt());
    }

    @Test
    void aMissingArgumentIsAToolErrorTheModelCanRead() {
        JsonObject r = callTool("echo", "{}");
        assertTrue(r.get("isError").getAsBoolean());
        assertTrue(r.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString().contains("text"));
        assertEquals(List.of("echo:false"), calls);
    }

    @Test
    void anUnexpectedExceptionIsAToolError() {
        JsonObject r = callTool("boom", "{}");
        assertTrue(r.get("isError").getAsBoolean());
        assertTrue(r.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString().contains("kaput"));
    }

    @Test
    void unknownAndSwitchedOffToolsAreProtocolErrors() {
        JsonObject r = call("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"extra\"}}");
        assertEquals(McpServer.INVALID_PARAMS, r.getAsJsonObject("error").get("code").getAsInt());
        assertEquals(3, r.get("id").getAsInt());
    }

    @Test
    void unknownMethodAndBadJson() {
        assertEquals(McpServer.METHOD_NOT_FOUND, call("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"resources/list\"}")
                .getAsJsonObject("error").get("code").getAsInt());
        assertEquals(McpServer.PARSE_ERROR, call("{nope").getAsJsonObject("error").get("code").getAsInt());
    }

    @Test
    void batchesReplyOnlyToRequests() {
        String reply = server.handle("[{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"},"
                + "{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"ping\"}]");
        JsonArray replies = JsonParser.parseString(reply).getAsJsonArray();
        assertEquals(1, replies.size());
        assertEquals("a", replies.get(0).getAsJsonObject().get("id").getAsString());
    }

    @Test
    void argsAcceptNumbersAndBooleansAsStrings() {
        McpArgs args = new McpArgs(JsonParser.parseString("{\"n\":\"4\",\"b\":\"true\",\"d\":2.0}").getAsJsonObject());
        assertEquals(4, args.integer("n"));
        assertTrue(args.optBool("b", false));
        assertEquals(2, args.integer("d"));
        assertThrows(McpToolException.class,
                () -> new McpArgs(JsonParser.parseString("{\"n\":2.5}").getAsJsonObject()).integer("n"));
    }

    @Test
    void argsRefuseNumbersThatAreNotFinite() {
        McpArgs args = new McpArgs(JsonParser.parseString("{\"a\":\"NaN\",\"b\":\"Infinity\",\"c\":\"1.5\"}").getAsJsonObject());
        assertThrows(McpToolException.class, () -> args.optDouble("a", 0));
        assertThrows(McpToolException.class, () -> args.optDouble("b", 0));
        assertThrows(McpToolException.class, () -> args.integer("a"));
        assertEquals(1.5, args.optDouble("c", 0));
    }

    @Test
    void toolNamesAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> McpTool.builder("has space"));
    }
}
