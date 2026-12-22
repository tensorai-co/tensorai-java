package co.tensorai;

import java.util.List;
import java.util.Map;

/** The answer, or one part of a streamed one. */
public final class ChatCompletion extends JsonObject {
  ChatCompletion(Map<String, Object> json) {
    super(json);
  }

  /** The answer's text, or in a stream its next piece. It's "" if there is none. */
  public String text() {
    if (choices().isEmpty() || choices().get(0).message().content() == null) return "";
    return choices().get(0).message().content();
  }

  /** The answers. In a stream, the part that only has the usage has none. */
  public List<Choice> choices() {
    return list("choices", Choice::new);
  }

  /** The answer's ID. */
  public String id() {
    return text("id");
  }

  /** The model that answered. */
  public String model() {
    return text("model");
  }

  /** The tokens used, or null. */
  public Usage usage() {
    return object("usage", Usage::new);
  }

  /** One of the answers. */
  public static final class Choice extends JsonObject {
    Choice(Map<String, Object> json) {
      super(json);
    }

    /** The answer's place in the list. */
    public int index() {
      return (int) number("index");
    }

    /** What the model wrote. In a stream, what's new. */
    public Message message() {
      return object(json().containsKey("delta") ? "delta" : "message", Message::new);
    }

    /** stop, length, tool_calls or content_filter. It's null until the end of a stream. */
    public String finishReason() {
      return text("finish_reason");
    }
  }

  /** The tokens an answer used. */
  public static final class Usage extends JsonObject {
    Usage(Map<String, Object> json) {
      super(json);
    }

    /** What you sent. */
    public long promptTokens() {
      return number("prompt_tokens");
    }

    /** What the model wrote, thinking included. */
    public long completionTokens() {
      return number("completion_tokens");
    }

    /** Both together. */
    public long totalTokens() {
      return number("total_tokens");
    }
  }
}
