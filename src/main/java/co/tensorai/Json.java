package co.tensorai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes JSON. Objects are maps, arrays are lists, and numbers are {@link Long} or {@link Double}.
 *
 * <pre>{@code
 * Map<?, ?> arguments = (Map<?, ?>) Json.parse(call.arguments());
 * }</pre>
 */
public final class Json {
  private static final int DEEPEST = 500;
  private final String text;
  private int at;
  private int depth;

  private Json(String text) {
    this.text = text;
  }

  /**
   * Reads JSON.
   *
   * @throws IllegalArgumentException if it isn't valid
   */
  public static Object parse(String text) {
    Json json = new Json(text);
    Object value = json.value();
    json.space();
    if (json.at < text.length()) throw json.wrong();
    return value;
  }

  /** Writes maps, lists, text, numbers, booleans, null, and anything that is a {@link JsonObject}. */
  public static String write(Object value) {
    StringBuilder out = new StringBuilder();
    write(value, out);
    return out.toString();
  }

  private static void write(Object value, StringBuilder out) {
    if (value instanceof JsonObject) {
      write(((JsonObject) value).json(), out);
    } else if (value instanceof Map) {
      char before = '{';
      for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
        out.append(before);
        quote(String.valueOf(entry.getKey()), out);
        write(entry.getValue(), out.append(':'));
        before = ',';
      }
      out.append(before == '{' ? "{}" : "}");
    } else if (value instanceof Iterable) {
      char before = '[';
      for (Object item : (Iterable<?>) value) {
        write(item, out.append(before));
        before = ',';
      }
      out.append(before == '[' ? "[]" : "]");
    } else if (value == null || value instanceof Boolean || value instanceof Number && Double.isFinite(((Number) value).doubleValue())) {
      out.append(value);
    } else if (value instanceof CharSequence) {
      quote(value.toString(), out);
    } else {
      throw new IllegalArgumentException(value + " can't be written as JSON");
    }
  }

  private static void quote(String text, StringBuilder out) {
    out.append('"');
    for (char letter : text.toCharArray()) {
      if (letter == '"' || letter == '\\') out.append('\\').append(letter);
      else if (letter < ' ' || Character.isSurrogate(letter)) out.append(String.format("\\u%04x", (int) letter));
      else out.append(letter);
    }
    out.append('"');
  }

  private Object value() {
    char first = next();
    if (first == '{' || first == '[') {
      if (++depth > DEEPEST) throw wrong();
      Object value = first == '{' ? object() : list();
      depth--;
      return value;
    }
    if (first == '"') return string();
    at--;
    if (word("true")) return true;
    if (word("false")) return false;
    if (word("null")) return null;
    return number();
  }

  private Map<String, Object> object() {
    Map<String, Object> object = new LinkedHashMap<>();
    if (skip('}')) return object;
    do {
      expect('"');
      String name = string();
      expect(':');
      object.put(name, value());
    } while (skip(','));
    expect('}');
    return object;
  }

  private List<Object> list() {
    List<Object> list = new ArrayList<>();
    if (skip(']')) return list;
    do list.add(value()); while (skip(','));
    expect(']');
    return list;
  }

  private String string() {
    StringBuilder out = new StringBuilder();
    while (at < text.length()) {
      char letter = text.charAt(at++);
      if (letter == '"') return out.toString();
      if (letter < ' ') throw wrong();
      if (letter != '\\') {
        out.append(letter);
        continue;
      }
      if (at == text.length()) break;
      char escape = text.charAt(at++);
      int known = "\"\\/bfnrt".indexOf(escape);
      if (known >= 0) {
        out.append("\"\\/\b\f\n\r\t".charAt(known));
      } else if (escape == 'u' && at + 4 <= text.length() && text.substring(at, at + 4).matches("[0-9a-fA-F]{4}")) {
        out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
        at += 4;
      } else {
        throw wrong();
      }
    }
    throw wrong();
  }

  private Number number() {
    int start = at;
    while (at < text.length() && "+-.0123456789Ee".indexOf(text.charAt(at)) >= 0) at++;
    String number = text.substring(start, at);
    if (!number.matches("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?")) throw wrong();
    if (number.matches("-?\\d{1,18}")) return Long.valueOf(number);
    return Double.valueOf(number);
  }

  private void space() {
    while (at < text.length() && " \t\r\n".indexOf(text.charAt(at)) >= 0) at++;
  }

  private char next() {
    space();
    if (at == text.length()) throw wrong();
    return text.charAt(at++);
  }

  private boolean skip(char wanted) {
    boolean found = next() == wanted;
    if (!found) at--;
    return found;
  }

  private void expect(char wanted) {
    if (next() != wanted) throw wrong();
  }

  private boolean word(String word) {
    boolean found = text.startsWith(word, at);
    if (found) at += word.length();
    return found;
  }

  private IllegalArgumentException wrong() {
    return new IllegalArgumentException("Invalid JSON near character " + at);
  }
}
