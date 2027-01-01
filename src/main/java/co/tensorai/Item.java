package co.tensorai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A step of an answer or a conversation: a message, reasoning, a function_call, a web_search_call, or a newer type. It goes back to the server exactly as it came. */
public final class Item extends JsonObject {
  /** Any item, as a map of its fields. */
  public Item(Map<String, ?> json) {
    super(new LinkedHashMap<>(json));
  }

  /**
   * Something the user says.
   *
   * @param images pictures to look at: what {@link TensorAI#imageUrl} returns, or addresses
   */
  public static Item user(String text, String... images) {
    return message("user", text, images);
  }

  /** An instruction to the model. */
  public static Item system(String text) {
    return message("system", text);
  }

  /** What a function gave for the call with this ID. */
  public static Item functionOutput(String callId, String output) {
    return new Item(Map.of("type", "function_call_output", "call_id", callId, "output", output));
  }

  private static Item message(String role, String text, String... images) {
    List<Object> parts = new ArrayList<>(List.of(Map.of("type", "input_text", "text", text)));
    for (String address : images) parts.add(Map.of("type", "input_image", "image_url", address));
    return new Item(Map.of("type", "message", "role", role, "content", parts));
  }

  /** What it is. */
  public String type() {
    return text("type");
  }

  /** The item's ID. */
  public String id() {
    return text("id");
  }

  /** completed, incomplete or in_progress. */
  public String status() {
    return text("status");
  }

  /** For messages: who wrote it. */
  public String role() {
    return text("role");
  }

  /** For messages and reasoning: their parts. */
  public List<Content> content() {
    return list("content", Content::new);
  }

  /** For function calls: the ID to return the result with. */
  public String callId() {
    return text("call_id");
  }

  /** For function calls: the function. */
  public String name() {
    return text("name");
  }

  /** For function calls: the arguments, which {@link Json#parse} reads. */
  public String arguments() {
    return text("arguments");
  }

  /** A part of a message: output_text, refusal, reasoning_text, input_text or input_image. */
  public static final class Content extends JsonObject {
    Content(Map<String, Object> json) {
      super(json);
    }

    /** What it is. */
    public String type() {
      return text("type");
    }

    /** The text. */
    public String text() {
      return text("text");
    }

    /** The address of a picture. */
    public String imageUrl() {
      return text("image_url");
    }

    /** Why the model won't answer. */
    public String refusal() {
      return text("refusal");
    }

    /** The sources of the text. */
    public List<Annotation> annotations() {
      return list("annotations", Annotation::new);
    }
  }

  /** A source for part of the text, when its type is url_citation. */
  public static final class Annotation extends JsonObject {
    Annotation(Map<String, Object> json) {
      super(json);
    }

    /** What it is. */
    public String type() {
      return text("type");
    }

    /** The page. */
    public String url() {
      return text("url");
    }

    /** The page's title. */
    public String title() {
      return text("title");
    }

    /** Where the part of the text starts. */
    public int startIndex() {
      return (int) number("start_index");
    }

    /** Where the part of the text ends. */
    public int endIndex() {
      return (int) number("end_index");
    }
  }
}
