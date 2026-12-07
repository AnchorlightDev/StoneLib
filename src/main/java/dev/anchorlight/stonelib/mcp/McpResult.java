package dev.anchorlight.stonelib.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * What a tool call returns: text for the model, optional structured data, and whether it failed.
 *
 * <pre>{@code
 * return McpResult.text("Moved to item 4 of 9: Sermon");
 * return McpResult.json(Map.of("id", id, "title", title));   // text + structuredContent
 * return McpResult.error("Nothing is on screen.");
 * }</pre>
 */
public final class McpResult {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();

    private final String text;
    private final JsonObject structured;
    private final boolean error;

    private McpResult(String text, JsonObject structured, boolean error) {
        this.text = text == null ? "" : text;
        this.structured = structured;
        this.error = error;
    }

    /** A plain text result. */
    public static McpResult text(String text) {
        return new McpResult(text, null, false);
    }

    /**
     * A data result. Maps, lists, records and Gson elements all work. The model gets the JSON as
     * text, and clients that read {@code structuredContent} get it as an object. A value that is
     * not a JSON object (a list, say) is wrapped as {@code {"result": ...}} for the structured copy,
     * since the protocol only allows an object there.
     */
    public static McpResult json(Object value) {
        JsonElement tree = value instanceof JsonElement e ? e : GSON.toJsonTree(value);
        JsonObject structured;
        if (tree.isJsonObject()) {
            structured = tree.getAsJsonObject();
        } else {
            structured = new JsonObject();
            structured.add("result", tree);
        }
        return new McpResult(GSON.toJson(tree), structured, false);
    }

    /** A failure the model should read and act on. */
    public static McpResult error(String message) {
        return new McpResult(message, null, true);
    }

    public String text() {
        return text;
    }

    public boolean isError() {
        return error;
    }

    /** The {@code CallToolResult} object sent back to the client. */
    JsonObject toJson() {
        JsonObject out = new JsonObject();
        JsonArray content = new JsonArray();
        JsonObject block = new JsonObject();
        block.addProperty("type", "text");
        block.addProperty("text", text);
        content.add(block);
        out.add("content", content);
        if (structured != null) {
            out.add("structuredContent", structured);
        }
        if (error) {
            out.addProperty("isError", true);
        }
        return out;
    }
}
