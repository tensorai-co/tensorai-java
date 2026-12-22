package co.tensorai;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * The options that both endpoints have.
 *
 * @param <T> the request itself
 */
public abstract class Request<T extends Request<T>> extends JsonObject {
  Request(String model) {
    super(new LinkedHashMap<>());
    set("model", model);
  }

  /** Sets any option by its name in the OpenAI API specification, or one that only your server has. Values can be maps, lists, text, numbers and booleans. */
  @SuppressWarnings("unchecked")
  public final T set(String name, Object value) {
    json().put(name, value);
    return (T) this;
  }

  /** What the model may use. */
  public final T tools(Tool... tools) {
    return set("tools", List.copyOf(Arrays.asList(tools)));
  }

  /** "auto", "none", "required", or a map that names a tool. */
  public final T toolChoice(Object choice) {
    return set("tool_choice", choice);
  }

  /** How varied the answers are. */
  public final T temperature(double temperature) {
    return set("temperature", temperature);
  }

  /** Another way to set how varied the answers are. */
  public final T topP(double topP) {
    return set("top_p", topP);
  }
}
