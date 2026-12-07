package dev.anchorlight.stonelib.mcp;

/**
 * Thrown by a tool to fail with a message the model should read, such as "No plan with that id".
 *
 * <p>The message goes back as a tool result with {@code isError: true}, not as a protocol error, so
 * the model sees it and can correct its next call. Write it for that reader: say what was wrong and,
 * where it helps, what to call instead.
 */
public class McpToolException extends RuntimeException {

    public McpToolException(String message) {
        super(message);
    }
}
