package dev.anchorlight.stonelib.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;

/**
 * The arguments of one tool call, read with types.
 *
 * <p>A missing required argument, or one of the wrong type, throws {@link McpToolException} with a
 * message naming the argument, so the model sees what to fix. Numbers sent as strings ({@code "3"})
 * and booleans sent as strings ({@code "true"}) are accepted, since models send both.
 */
public final class McpArgs {

    private final JsonObject args;

    public McpArgs(JsonObject args) {
        this.args = args == null ? new JsonObject() : args;
    }

    /** The raw arguments object. */
    public JsonObject raw() {
        return args;
    }

    public boolean has(String name) {
        return args.has(name) && !args.get(name).isJsonNull();
    }

    /** A required, non-blank string, trimmed. */
    public String string(String name) {
        String value = optString(name, null);
        if (value == null || value.isBlank()) {
            throw new McpToolException("Missing required argument: " + name);
        }
        return value.trim();
    }

    /** An optional string, or {@code fallback} when absent. Blank strings are returned as given. */
    public String optString(String name, String fallback) {
        if (!has(name)) return fallback;
        JsonElement el = args.get(name);
        if (el.isJsonPrimitive()) return el.getAsString();
        throw new McpToolException("Argument " + name + " must be a string.");
    }

    /** A required whole number. */
    public int integer(String name) {
        if (!has(name)) throw new McpToolException("Missing required argument: " + name);
        return toInt(name, args.get(name));
    }

    /** An optional whole number, or {@code fallback} when absent. */
    public int optInt(String name, int fallback) {
        return has(name) ? toInt(name, args.get(name)) : fallback;
    }

    /** An optional finite number, or {@code fallback} when absent. */
    public double optDouble(String name, double fallback) {
        if (!has(name)) return fallback;
        JsonElement el = args.get(name);
        try {
            if (el.isJsonPrimitive()) {
                // Double.parseDouble also reads "NaN" and "Infinity", which no tool means.
                double d = Double.parseDouble(el.getAsString().trim());
                if (Double.isFinite(d)) return d;
            }
        } catch (NumberFormatException ignored) {
            // falls through to the error below
        }
        throw new McpToolException("Argument " + name + " must be a number.");
    }

    /** An optional boolean, or {@code fallback} when absent. */
    public boolean optBool(String name, boolean fallback) {
        if (!has(name)) return fallback;
        JsonElement el = args.get(name);
        if (el.isJsonPrimitive()) {
            JsonPrimitive p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean();
            String s = p.getAsString().trim();
            if (s.equalsIgnoreCase("true")) return true;
            if (s.equalsIgnoreCase("false")) return false;
        }
        throw new McpToolException("Argument " + name + " must be true or false.");
    }

    /** A required list of strings. */
    public List<String> stringList(String name) {
        if (!has(name)) throw new McpToolException("Missing required argument: " + name);
        JsonElement el = args.get(name);
        if (!el.isJsonArray()) throw new McpToolException("Argument " + name + " must be a list of strings.");
        List<String> out = new ArrayList<>();
        for (JsonElement item : el.getAsJsonArray()) {
            if (!item.isJsonPrimitive()) throw new McpToolException("Argument " + name + " must be a list of strings.");
            out.add(item.getAsString());
        }
        return out;
    }

    /** An optional object, or null when absent. */
    public JsonObject optObject(String name) {
        if (!has(name)) return null;
        JsonElement el = args.get(name);
        if (el.isJsonObject()) return el.getAsJsonObject();
        throw new McpToolException("Argument " + name + " must be an object.");
    }

    /** An optional array, or null when absent. */
    public JsonArray optArray(String name) {
        if (!has(name)) return null;
        JsonElement el = args.get(name);
        if (el.isJsonArray()) return el.getAsJsonArray();
        throw new McpToolException("Argument " + name + " must be a list.");
    }

    private static int toInt(String name, JsonElement el) {
        try {
            if (el.isJsonPrimitive()) {
                double d = Double.parseDouble(el.getAsString().trim());
                if (d == Math.rint(d) && Math.abs(d) <= Integer.MAX_VALUE) return (int) d;
            }
        } catch (NumberFormatException ignored) {
            // falls through to the error below
        }
        throw new McpToolException("Argument " + name + " must be a whole number.");
    }
}
