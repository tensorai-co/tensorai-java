package co.tensorai;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Something that is sent or received as JSON. */
public abstract class JsonObject {
  private final Map<String, Object> json;

  JsonObject(Map<String, Object> json) {
    this.json = json;
  }

  /** All of its JSON, with any fields that have no method here. */
  public final Map<String, Object> json() {
    return json;
  }

  /** The JSON as text. */
  @Override
  public final String toString() {
    return Json.write(json);
  }

  /** The text of a field, or null. */
  final String text(String name) {
    Object value = json.get(name);
    return value instanceof String ? (String) value : null;
  }

  /** The number in a field, or 0. */
  final long number(String name) {
    Object value = json.get(name);
    return value instanceof Number ? ((Number) value).longValue() : 0;
  }

  /** The texts in a field. */
  final List<String> texts(String name) {
    Object value = json.get(name);
    if (!(value instanceof List)) return List.of();
    return ((List<?>) value).stream().map(String::valueOf).collect(Collectors.toList());
  }

  /** The object in a field, or null. */
  final <T> T object(String name, Function<Map<String, Object>, T> wrap) {
    Object value = json.get(name);
    return value instanceof Map ? wrap.apply(cast(value)) : null;
  }

  /** The objects in a field. */
  final <T> List<T> list(String name, Function<Map<String, Object>, T> wrap) {
    Object value = json.get(name);
    if (!(value instanceof List)) return List.of();
    return ((List<?>) value).stream().filter(Map.class::isInstance).map(item -> wrap.apply(cast(item))).collect(Collectors.toList());
  }

  /** JSON objects always have text for keys. */
  @SuppressWarnings("unchecked")
  static Map<String, Object> cast(Object value) {
    return (Map<String, Object>) value;
  }
}
