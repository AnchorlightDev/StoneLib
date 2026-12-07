package dev.anchorlight.stonelib.mcp;

import com.google.gson.JsonObject;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/**
 * One tool an {@link McpServer} offers: its name, what it does, its arguments and its handler.
 *
 * <pre>{@code
 * McpTool next = McpTool.builder("service_next")
 *         .title("Next service item")
 *         .description("Moves the running service to its next item.")
 *         .destructive()
 *         .handler(args -> McpResult.text(engine.advance()))
 *         .build();
 * }</pre>
 *
 * <p>The hints ({@link Builder#readOnly()}, {@link Builder#destructive()}) are sent to the client as
 * tool annotations. Clients use them to decide when to ask the person before calling a tool, so mark
 * every tool honestly: they are hints, not enforcement.
 */
public final class McpTool {

    /** Tool names clients accept everywhere: letters, digits, underscore and hyphen. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    /** Runs one call. Throw {@link McpToolException} to fail with a message the model reads. */
    @FunctionalInterface
    public interface Handler {
        McpResult call(McpArgs args) throws Exception;
    }

    private final String name;
    private final String title;
    private final String description;
    private final JsonObject inputSchema;
    private final boolean readOnly;
    private final boolean destructive;
    private final boolean idempotent;
    private final BooleanSupplier available;
    private final Handler handler;

    private McpTool(Builder b) {
        this.name = b.name;
        this.title = b.title;
        this.description = b.description;
        this.inputSchema = b.inputSchema;
        this.readOnly = b.readOnly;
        this.destructive = b.destructive;
        this.idempotent = b.idempotent;
        this.available = b.available;
        this.handler = b.handler;
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    public String name() {
        return name;
    }

    public boolean readOnly() {
        return readOnly;
    }

    /** Whether the tool is offered right now (it may be switched off in config). */
    public boolean isAvailable() {
        return available.getAsBoolean();
    }

    McpResult call(McpArgs args) throws Exception {
        return handler.call(args);
    }

    /** The entry for {@code tools/list}. */
    JsonObject toJson() {
        JsonObject out = new JsonObject();
        out.addProperty("name", name);
        if (title != null) out.addProperty("title", title);
        out.addProperty("description", description);
        out.add("inputSchema", inputSchema.deepCopy());
        JsonObject hints = new JsonObject();
        if (title != null) hints.addProperty("title", title);
        hints.addProperty("readOnlyHint", readOnly);
        if (!readOnly) {
            hints.addProperty("destructiveHint", destructive);
            hints.addProperty("idempotentHint", idempotent);
        }
        hints.addProperty("openWorldHint", false);
        out.add("annotations", hints);
        return out;
    }

    public static final class Builder {
        private final String name;
        private String title;
        private String description;
        private JsonObject inputSchema = McpSchema.object().build();
        private boolean readOnly;
        private boolean destructive = true;
        private boolean idempotent;
        private BooleanSupplier available = () -> true;
        private Handler handler;

        private Builder(String name) {
            if (name == null || !NAME.matcher(name).matches()) {
                throw new IllegalArgumentException("Tool names use letters, digits, _ and - only: " + name);
            }
            this.name = name;
        }

        /** A short human name, shown by clients that display tools. */
        public Builder title(String title) {
            this.title = title;
            return this;
        }

        /** What the tool does and when to use it. This is what the model reads to choose a tool. */
        public Builder description(String description) {
            this.description = description;
            return this;
        }

        /** The argument schema, usually from {@link McpSchema}. Defaults to no arguments. */
        public Builder input(JsonObject inputSchema) {
            this.inputSchema = Objects.requireNonNull(inputSchema, "inputSchema");
            return this;
        }

        /** The tool only reads. */
        public Builder readOnly() {
            this.readOnly = true;
            this.destructive = false;
            this.idempotent = true;
            return this;
        }

        /** The tool changes stored data in a way that adds or edits and can be undone by another call. */
        public Builder additive() {
            this.readOnly = false;
            this.destructive = false;
            return this;
        }

        /** The tool deletes data or changes something people are watching. This is the default. */
        public Builder destructive() {
            this.readOnly = false;
            this.destructive = true;
            return this;
        }

        /** Calling the tool twice with the same arguments has the same effect as calling it once. */
        public Builder idempotent() {
            this.idempotent = true;
            return this;
        }

        /** Offer the tool only while this returns true, such as a config switch. Checked on every request. */
        public Builder availableWhen(BooleanSupplier available) {
            this.available = Objects.requireNonNull(available, "available");
            return this;
        }

        public Builder handler(Handler handler) {
            this.handler = handler;
            return this;
        }

        public McpTool build() {
            if (description == null || description.isBlank()) {
                throw new IllegalStateException("Tool " + name + " needs a description");
            }
            Objects.requireNonNull(handler, "Tool " + name + " needs a handler");
            return new McpTool(this);
        }
    }
}
