package co.tensorai;

import java.util.List;
import java.util.Map;

/** What to send to the Responses API. */
public final class ResponseRequest extends Request<ResponseRequest> {
  /** Asks a question. */
  public ResponseRequest(String model, String input) {
    super(model);
    set("input", input);
  }

  /** Continues a conversation, or returns a function's result. */
  public ResponseRequest(String model, List<Item> input) {
    super(model);
    set("input", List.copyOf(input));
  }

  /** What the model should keep in mind. */
  public ResponseRequest instructions(String instructions) {
    return set("instructions", instructions);
  }

  /** The longest answer, thinking included. */
  public ResponseRequest maxOutputTokens(int tokens) {
    return set("max_output_tokens", tokens);
  }

  /** How much the model thinks: none, minimal, low, medium, high, xhigh or max. */
  public ResponseRequest effort(String effort) {
    return set("reasoning", Map.of("effort", effort));
  }

  /** Makes the answer JSON that fits a schema. */
  public ResponseRequest jsonSchema(String name, Map<String, ?> schema) {
    return set("text", Map.of("format", Map.of("type", "json_schema", "name", name, "schema", schema, "strict", true)));
  }
}
