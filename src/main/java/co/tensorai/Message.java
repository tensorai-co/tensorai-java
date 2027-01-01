package co.tensorai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One turn of a chat. */
public final class Message extends JsonObject {
  /** Any message, as a map of its fields. */
  public Message(Map<String, ?> json) {
    super(new LinkedHashMap<>(json));
  }

  /**
   * Something the user says.
   *
   * @param images pictures to look at: what {@link TensorAI#imageUrl} returns, or addresses
   */
  public static Message user(String text, String... images) {
    if (images.length == 0) return new Message(Map.of("role", "user", "content", text));
    List<Object> parts = new ArrayList<>(List.of(Map.of("type", "text", "text", text)));
    for (String address : images) parts.add(Map.of("type", "image_url", "image_url", Map.of("url", address)));
    return new Message(Map.of("role", "user", "content", parts));
  }

  /** An instruction to the model. */
  public static Message system(String text) {
    return new Message(Map.of("role", "system", "content", text));
  }

  /** What a function gave for the call with this ID. */
  public static Message tool(String callId, String output) {
    return new Message(Map.of("role", "tool", "tool_call_id", callId, "content", output));
  }

  /** system, user, assistant or tool. */
  public String role() {
    return text("role");
  }

  /** The text, or null. */
  public String content() {
    return text("content");
  }

  /** What the model thought, from servers such as oLLM, or null. */
  public String reasoningContent() {
    return text("reasoning_content");
  }

  /** The calls the model asks for. */
  public List<ToolCall> toolCalls() {
    return list("tool_calls", ToolCall::new);
  }

  /** A function the model wants called. In a stream, join the arguments of the parts that share an index. */
  public static final class ToolCall extends JsonObject {
    ToolCall(Map<String, Object> json) {
      super(json);
    }

    /** The call's place, in a stream. */
    public int index() {
      return (int) number("index");
    }

    /** The ID to return the result with. */
    public String id() {
      return text("id");
    }

    /** The function. */
    public String name() {
      return object("function", function -> new ToolCall(function).text("name"));
    }

    /** The arguments, which {@link Json#parse} reads. */
    public String arguments() {
      return object("function", function -> new ToolCall(function).text("arguments"));
    }
  }
}
