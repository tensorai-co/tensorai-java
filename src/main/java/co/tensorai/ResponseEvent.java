package co.tensorai;

import java.util.Map;

/** One step of a streamed answer. The one with the answer's text is response.output_text.delta. */
public final class ResponseEvent extends JsonObject {
  ResponseEvent(Map<String, Object> json) {
    super(json);
  }

  /** What happened. */
  public String type() {
    return text("type");
  }

  /** The next piece of the answer's text, or "" if the event is about something else. */
  public String outputText() {
    return "response.output_text.delta".equals(type()) ? delta() : "";
  }

  /** In events that end in .delta: the next piece. */
  public String delta() {
    return text("delta");
  }

  /** In response.output_item.added and .done: the item. */
  public Item item() {
    return object("item", Item::new);
  }

  /** In events about the whole answer, such as response.completed: the answer. */
  public Response response() {
    return object("response", Response::new);
  }
}
