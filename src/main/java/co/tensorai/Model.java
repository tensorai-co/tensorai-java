package co.tensorai;

import java.util.Map;

/** Something the server can run. */
public final class Model extends JsonObject {
  Model(Map<String, Object> json) {
    super(json);
  }

  /** The name to use in requests. */
  public String id() {
    return text("id");
  }

  /** When it was added, in Unix time. */
  public long created() {
    return number("created");
  }

  /** Who runs it. */
  public String ownedBy() {
    return text("owned_by");
  }
}
