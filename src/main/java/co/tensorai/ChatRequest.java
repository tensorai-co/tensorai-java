package co.tensorai;

import java.util.List;
import java.util.Map;

/** What to send to Chat Completions. */
public final class ChatRequest extends Request<ChatRequest> {
  /** Asks a question. */
  public ChatRequest(String model, String question) {
    this(model, List.of(Message.user(question)));
  }

  /** Continues a conversation. */
  public ChatRequest(String model, List<Message> messages) {
    super(model);
    set("messages", List.copyOf(messages));
  }

  /** The longest answer, thinking included. */
  public ChatRequest maxCompletionTokens(int tokens) {
    return set("max_completion_tokens", tokens);
  }

  /** How much the model thinks: none, minimal, low, medium, high, xhigh or max. */
  public ChatRequest effort(String effort) {
    return set("reasoning_effort", effort);
  }

  /** Makes the answer JSON that fits a schema. */
  public ChatRequest jsonSchema(String name, Map<String, ?> schema) {
    return set("response_format", Map.of("type", "json_schema", "json_schema", Map.of("name", name, "schema", schema, "strict", true)));
  }
}
