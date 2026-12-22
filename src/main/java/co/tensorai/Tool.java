package co.tensorai;

import java.util.LinkedHashMap;
import java.util.Map;

/** Something the model may use. */
public final class Tool extends JsonObject {
  /** Any tool, as a map of its fields. */
  public Tool(Map<String, ?> json) {
    super(new LinkedHashMap<>(json));
  }

  /**
   * A function of yours that the model can ask to call.
   *
   * @param parameters a JSON schema
   */
  public static Tool function(String name, String description, Map<String, ?> parameters) {
    return new Tool(Map.of("type", "function", "name", name, "description", description, "parameters", parameters, "strict", true));
  }

  /** The same for Chat Completions, which has its own form. */
  public static Tool chatFunction(String name, String description, Map<String, ?> parameters) {
    return new Tool(Map.of("type", "function", "function", Map.of("name", name, "description", description, "parameters", parameters, "strict", true)));
  }

  /** Lets the model search the web. */
  public static Tool webSearch() {
    return new Tool(Map.of("type", "web_search"));
  }
}
