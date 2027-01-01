package co.tensorai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** What an answer must contain, from the OpenAI API specification, and the check for it. */
final class Spec {
  private Spec() {}

  // Each line is a shape and its fields:
  //
  //   name:kind     must be there
  //   name:kind?    must be there, but may be null
  //   name?:kind    may be missing or null
  //
  // A kind is string, number, any, or another shape. [kind] is a list. @ means the shape is named by
  // the value's own type, and types that aren't listed here are let through.
  //
  // A few details that some servers leave out may be missing here, though the specification
  // requires them. The answer is complete without them.
  private static final List<String> SHAPES = List.of(
      "response id:string object:string created_at:number status?:string model:string output:[@] usage?:usage error?:failure incomplete_details?:any",
      "message id:string role:string status:string content:[@]",
      "output_text text:string annotations:[@] logprobs:[any]?",
      "refusal refusal:string",
      "reasoning id:string summary:[any] content?:[@]",
      "function_call call_id:string name:string arguments:string",
      "web_search_call id:string status:string action?:any",
      "url_citation url:string title:string start_index:number end_index:number",
      "usage input_tokens:number input_tokens_details:any output_tokens:number output_tokens_details?:any total_tokens:number",
      "failure code:string message:string",
      "event sequence_number?:number",
      "start id:string object:string",
      "response.created response:start",
      "response.in_progress response:start",
      "response.completed response:response",
      "response.incomplete response:response",
      "response.failed response:response",
      "response.output_item.added output_index:number item:@",
      "response.output_item.done output_index:number item:@",
      "response.output_text.delta item_id:string output_index:number content_index:number delta:string",
      "response.output_text.done item_id:string output_index:number content_index:number text:string",
      "response.reasoning_text.delta item_id:string output_index:number content_index:number delta:string",
      "response.function_call_arguments.delta item_id:string output_index:number delta:string",
      "response.function_call_arguments.done item_id:string output_index:number arguments:string",
      "error message:string code:string? param:string?",
      "completion id:string object:string created:number model:string choices:[choice] usage?:chat_usage",
      "choice index:number finish_reason:string message:chat_message",
      "chat_message role:string content:string? reasoning_content?:string refusal?:string tool_calls?:[tool_call]",
      "tool_call id:string type:string function:function",
      "function name:string arguments:string",
      "chat_usage prompt_tokens:number completion_tokens:number total_tokens:number",
      "chunk id:string object:string created:number model:string choices:[chunk_choice] usage?:chat_usage",
      "chunk_choice index:number delta:delta finish_reason?:string",
      "delta content?:string reasoning_content?:string refusal?:string tool_calls?:[call_part]",
      "call_part index:number id?:string function?:any",
      "models object:string data:[model]",
      "model id:string object:string created:number owned_by:string status?:string progress?:number error?:string bytes?:number downloaded_bytes?:number memory_bytes?:number versions?:[string] capabilities?:[string] architecture?:architecture",
      "architecture input_modalities:[string] output_modalities:[string]",
      "deleted id:string deleted:any",
      "server version:string started_at:number model?:string devices:[device] disk:disk",
      "device id:string name:string memory_bytes?:number free_memory_bytes?:number",
      "disk free_bytes?:number models_bytes:number");

  private static final Pattern FIELD = Pattern.compile("(\\w+)(\\??):(.+?)(\\??)");

  private static final Map<String, List<Matcher>> FIELDS = SHAPES.stream()
      .map(line -> line.split(" "))
      .collect(Collectors.toMap(words -> words[0], words -> Arrays.stream(words).skip(1).map(Spec::read).collect(Collectors.toList())));

  private static Matcher read(String field) {
    Matcher parts = FIELD.matcher(field);
    if (!parts.matches()) throw new IllegalStateException(field);
    return parts;
  }

  /** Says what's wrong with a value, or null if it has the right shape. */
  static String check(Object value, String kind, String path) {
    String here = path.isEmpty() ? "the answer" : path;
    if (kind.equals("any")) return null;
    if (kind.equals("string")) return value instanceof String ? null : here + " should be text";
    if (kind.equals("number")) return value instanceof Number ? null : here + " should be a number";
    if (kind.startsWith("[")) {
      if (!(value instanceof List)) return here + " should be a list";
      int i = 0;
      for (Object item : (List<?>) value) {
        String problem = check(item, kind.substring(1, kind.length() - 1), path + "[" + i++ + "]");
        if (problem != null) return problem;
      }
      return null;
    }
    if (!(value instanceof Map)) return here + " should be an object";

    Map<?, ?> object = (Map<?, ?>) value;
    String prefix = path.isEmpty() ? "" : path + ".";
    List<Matcher> fields = new ArrayList<>(FIELDS.getOrDefault(kind, List.of()));
    if (kind.equals("@") || kind.equals("event")) {
      if (!(object.get("type") instanceof String)) return prefix + "type should be text";
      fields.addAll(FIELDS.getOrDefault(object.get("type"), List.of()));
    }
    for (Matcher field : fields) {
      String name = field.group(1);
      boolean optional = !field.group(2).isEmpty();
      if (!object.containsKey(name) && !optional) return prefix + name + " is missing";
      if (object.get(name) == null && (optional || !field.group(4).isEmpty())) continue;
      String problem = check(object.get(name), field.group(3), prefix + name);
      if (problem != null) return problem;
    }
    return null;
  }
}
