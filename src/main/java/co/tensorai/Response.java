package co.tensorai;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The answer. */
public final class Response extends JsonObject {
  Response(Map<String, Object> json) {
    super(json);
  }

  /** The answer as plain text, without thinking or calls. */
  public String outputText() {
    return output().stream().filter(item -> "message".equals(item.type())).flatMap(item -> item.content().stream())
        .filter(part -> "output_text".equals(part.type())).map(Item.Content::text).collect(Collectors.joining());
  }

  /** The calls the model asks for. */
  public List<Item> functionCalls() {
    return output().stream().filter(item -> "function_call".equals(item.type())).collect(Collectors.toList());
  }

  /** Messages, thinking and calls, in order. */
  public List<Item> output() {
    return list("output", Item::new);
  }

  /** The answer's ID. */
  public String id() {
    return text("id");
  }

  /** When it was made, in Unix time. */
  public long createdAt() {
    return number("created_at");
  }

  /** completed, incomplete, failed or in_progress. */
  public String status() {
    return text("status");
  }

  /** The model that answered. */
  public String model() {
    return text("model");
  }

  /** The tokens used, or null while the answer isn't complete. */
  public Usage usage() {
    return object("usage", Usage::new);
  }

  /** Why the answer was cut short, or null. */
  public String incompleteReason() {
    Object details = json().get("incomplete_details");
    return details instanceof Map ? (String) ((Map<?, ?>) details).get("reason") : null;
  }

  TensorAIException failure() {
    Object error = json().get("error");
    if (error != null) return TensorAIException.from(error, 0);
    return "failed".equals(status()) ? new TensorAIException("The answer failed.", "server_error") : null;
  }

  /** The tokens an answer used. */
  public static final class Usage extends JsonObject {
    Usage(Map<String, Object> json) {
      super(json);
    }

    /** What you sent. */
    public long inputTokens() {
      return number("input_tokens");
    }

    /** The part of the input the server already had. */
    public long cachedTokens() {
      Long tokens = object("input_tokens_details", details -> new Usage(details).number("cached_tokens"));
      return tokens == null ? 0 : tokens;
    }

    /** What the model wrote, thinking included. */
    public long outputTokens() {
      return number("output_tokens");
    }

    /** The part of the output that was thinking. */
    public long reasoningTokens() {
      Long tokens = object("output_tokens_details", details -> new Usage(details).number("reasoning_tokens"));
      return tokens == null ? 0 : tokens;
    }

    /** Both together. */
    public long totalTokens() {
      return number("total_tokens");
    }
  }
}
