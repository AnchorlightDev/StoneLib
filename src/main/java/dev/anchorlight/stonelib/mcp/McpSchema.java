package dev.anchorlight.stonelib.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Builds the JSON Schema for a tool's arguments, which is always an object.
 *
 * <pre>{@code
 * JsonObject schema = McpSchema.object()
 *         .string("planId", "The plan's id, from list_plans", true)
 *         .integer("index", "Item number, starting at 0", false)
 *         .choice("action", "What to do", true, "approve", "reject")
 *         .build();
 * }</pre>
 */
public final class McpSchema {

    private final JsonObject properties = new JsonObject();
    private final JsonArray required = new JsonArray();

    private McpSchema() {
    }

    /** A new object schema. A tool with no arguments uses {@code McpSchema.object().build()}. */
    public static McpSchema object() {
        return new McpSchema();
    }

    public McpSchema string(String name, String description, boolean isRequired) {
        return property(name, type("string", description), isRequired);
    }

    public McpSchema integer(String name, String description, boolean isRequired) {
        return property(name, type("integer", description), isRequired);
    }

    public McpSchema number(String name, String description, boolean isRequired) {
        return property(name, type("number", description), isRequired);
    }

    public McpSchema bool(String name, String description, boolean isRequired) {
        return property(name, type("boolean", description), isRequired);
    }

    /** A string that must be one of {@code values}. */
    public McpSchema choice(String name, String description, boolean isRequired, String... values) {
        JsonObject p = type("string", description);
        JsonArray options = new JsonArray();
        for (String v : values) options.add(v);
        p.add("enum", options);
        return property(name, p, isRequired);
    }

    /** A list of strings. */
    public McpSchema stringList(String name, String description, boolean isRequired) {
        JsonObject p = type("array", description);
        JsonObject items = new JsonObject();
        items.addProperty("type", "string");
        p.add("items", items);
        return property(name, p, isRequired);
    }

    /** Any property, from a schema you built yourself (an object or list of objects, say). */
    public McpSchema property(String name, JsonObject schema, boolean isRequired) {
        properties.add(name, schema);
        if (isRequired) required.add(name);
        return this;
    }

    public JsonObject build() {
        JsonObject out = new JsonObject();
        out.addProperty("type", "object");
        out.add("properties", properties.deepCopy());
        if (!required.isEmpty()) out.add("required", required.deepCopy());
        return out;
    }

    /** A schema of one JSON type with a description, for building nested schemas by hand. */
    public static JsonObject type(String type, String description) {
        JsonObject p = new JsonObject();
        p.addProperty("type", type);
        if (description != null && !description.isBlank()) p.addProperty("description", description);
        return p;
    }
}
