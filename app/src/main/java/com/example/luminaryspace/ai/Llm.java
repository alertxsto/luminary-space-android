package com.example.luminaryspace.ai;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Consumer;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public final class Llm {
    private Llm() {
    }

    public static final class ToolCall {
        public String id, name = "", signature;
        public final StringBuilder args = new StringBuilder();

        public ToolCall(String id, String name, String args) {
            this.id = id;
            this.name = name;
            this.args.append(args);
        }
    }

    public static final class Msg {
        public final String role;
        public String text = "", callId, name;
        public final List<String[]> files = new ArrayList<>();
        public List<ToolCall> calls = new ArrayList<>();
        public JSONArray thinking;

        public Msg(String role, String text) {
            this.role = role;
            this.text = text;
        }

        public static Msg tool(ToolCall call, String content) {
            Msg m = new Msg("tool", content);
            m.callId = call.id;
            m.name = call.name;
            return m;
        }
    }

    public static final class Ask {
        public JSONObject provider;
        public String model, system, thinking = "low", mode = "none", sessionId;
        public JSONArray tools = new JSONArray();
        public List<Msg> messages = new ArrayList<>();
        public Consumer<String> onText, onThinking;
        public Consumer<Call> onCall;
        public volatile boolean stopped;
    }

    public static final class Turn {
        public final StringBuilder text = new StringBuilder();
        public List<ToolCall> calls = new ArrayList<>();
        public final JSONArray thinking = new JSONArray();
    }

    public static Turn run(Ask o) throws Exception {
        switch (J.str(o.provider, "kind")) {
            case "anthropic":
                return anthropic(o);
            case "gemini":
                return gemini(o);
            case "openai_responses":
                return responses(o);
            default:
                return chat(o);
        }
    }

    private interface Fix {
        boolean apply(int status, String error);
    }

    private interface Event {
        void accept(JSONObject event) throws Exception;
    }

    static String errorText(String raw) {
        JSONObject body = raw.trim().startsWith("[") ? J.parseArray(raw).optJSONObject(0) : J.parse(raw);
        String message = J.str(J.sub(body, "error"), "message");
        if (message.isEmpty()) message = J.str(body, "message");
        if (message.isEmpty()) message = J.str(body, "detail");
        if (message.isEmpty()) message = raw.trim();
        return message.substring(0, Math.min(260, message.length()));
    }

    private static void stream(Ask o, String url, JSONObject headers, JSONObject body, Fix fix, Event event) throws Exception {
        String name = J.str(o.provider, "name");
        while (true) {
            Request.Builder builder = Net.request(url, headers);
            JSONObject extra = J.sub(o.provider, "headers");
            for (java.util.Iterator<String> it = extra.keys(); it.hasNext(); ) {
                String key = it.next();
                builder.header(key, extra.optString(key));
            }
            Call call = Net.CLIENT.newCall(builder.post(RequestBody.create(body.toString(), MediaType.get("application/json"))).build());
            if (o.onCall != null) o.onCall.accept(call);
            if (o.stopped) throw new IOException("Dihentikan");
            Response response;
            try {
                response = call.execute();
            } catch (IOException e) {
                throw new IOException("Gagal menghubungi " + name + ": " + e.getMessage());
            }
            try (Response open = response) {
                if (!open.isSuccessful()) {
                    String text = open.body().string();
                    if (fix != null && fix.apply(open.code(), text)) continue;
                    throw new IOException(name + " HTTP " + open.code() + ": " + errorText(text));
                }
                String line;
                while ((line = open.body().source().readUtf8Line()) != null) {
                    if (!line.startsWith("data:")) continue;
                    String data = line.substring(5).trim();
                    if (data.startsWith("{")) event.accept(J.parse(data));
                }
                return;
            }
        }
    }

    private static Fix dropRefused(JSONObject body) {
        return (status, text) -> {
            if (status != 400) return false;
            for (String field : new String[]{"stream_options", "prompt_cache_key", "reasoning_effort"})
                if (body.has(field) && text.contains(field)) {
                    body.remove(field);
                    return true;
                }
            return false;
        };
    }

    private static String effort(Ask o) {
        if (o.thinking.equals("minimal") || o.thinking.equals("low")) return "low";
        return o.thinking.equals("medium") ? "medium" : "high";
    }

    private static String base(Ask o) {
        return J.str(o.provider, "base_url").replaceAll("/+$", "");
    }

    private static boolean isPdf(String[] file) {
        return file[0].equals("application/pdf");
    }

    private static String dataUrl(String[] file) {
        return "data:" + file[0] + ";base64," + file[1];
    }

    private static JSONObject bearer(Ask o) {
        JSONObject headers = new JSONObject();
        if (!J.str(o.provider, "api_key").isEmpty()) J.put(headers, "Authorization", "Bearer " + J.str(o.provider, "api_key"));
        return headers;
    }

    private static Turn chat(Ask o) throws Exception {
        String url = base(o).endsWith("/chat/completions") ? base(o) : base(o) + "/chat/completions";
        JSONArray messages = new JSONArray().put(J.obj("role", "system", "content", o.system));
        for (Msg m : o.messages) {
            if (m.role.equals("user")) {
                Object content = m.text;
                if (!m.files.isEmpty()) {
                    JSONArray parts = new JSONArray().put(J.obj("type", "text", "text", m.text));
                    for (String[] f : m.files)
                        parts.put(isPdf(f) ? J.obj("type", "file", "file", J.obj("filename", "lampiran.pdf", "file_data", dataUrl(f)))
                                : J.obj("type", "image_url", "image_url", J.obj("url", dataUrl(f))));
                    content = parts;
                }
                messages.put(J.obj("role", "user", "content", content));
            } else if (m.role.equals("assistant")) {
                JSONObject row = J.obj("role", "assistant", "content", m.text.isEmpty() ? null : m.text);
                if (!m.calls.isEmpty()) {
                    JSONArray calls = new JSONArray();
                    for (ToolCall c : m.calls)
                        calls.put(J.obj("id", c.id, "type", "function", "function", J.obj("name", c.name, "arguments", c.args.toString())));
                    J.put(row, "tool_calls", calls);
                }
                messages.put(row);
            } else messages.put(J.obj("role", "tool", "tool_call_id", m.callId, "content", m.text));
        }
        JSONObject body = J.obj("model", o.model, "messages", messages, "stream", true, "stream_options", J.obj("include_usage", true));
        if (o.tools.length() > 0) {
            JSONArray tools = new JSONArray();
            for (JSONObject t : J.list(o.tools)) tools.put(J.obj("type", "function", "function", t));
            J.put(body, "tools", tools);
        }
        if (o.sessionId != null && url.contains("api.openai.com")) J.put(body, "prompt_cache_key", o.sessionId);
        if (!o.thinking.equals("off") && !o.mode.equals("none")) J.put(body, "reasoning_effort", effort(o));
        Turn turn = new Turn();
        TreeMap<Integer, ToolCall> calls = new TreeMap<>();
        stream(o, url, bearer(o), body, dropRefused(body), v -> {
            if (v.has("error") && !v.isNull("error")) throw new IOException("Error dari " + J.str(o.provider, "name") + ": " + errorText(v.toString()));
            JSONObject choice = J.arr(v, "choices").optJSONObject(0);
            JSONObject delta = J.sub(choice, "delta");
            String thought = J.str(delta, "reasoning_content");
            if (thought.isEmpty()) thought = J.str(delta, "reasoning");
            if (!thought.isEmpty()) o.onThinking.accept(thought);
            String content = J.str(delta, "content");
            if (!content.isEmpty()) {
                turn.text.append(content);
                o.onText.accept(content);
            }
            for (JSONObject tc : J.list(delta, "tool_calls")) {
                ToolCall call = calls.get(tc.optInt("index"));
                if (call == null) calls.put(tc.optInt("index"), call = new ToolCall(Db.id("call"), "", ""));
                if (!J.str(tc, "id").isEmpty()) call.id = J.str(tc, "id");
                call.name += J.str(J.sub(tc, "function"), "name");
                call.args.append(J.str(J.sub(tc, "function"), "arguments"));
            }
        });
        for (ToolCall c : calls.values()) if (!c.name.isEmpty()) turn.calls.add(c);
        return turn;
    }

    private static Turn responses(Ask o) throws Exception {
        String url = base(o).endsWith("/responses") ? base(o) : base(o) + "/responses";
        JSONArray input = new JSONArray();
        for (Msg m : o.messages) {
            if (m.role.equals("user")) {
                JSONArray content = new JSONArray().put(J.obj("type", "input_text", "text", m.text));
                for (String[] f : m.files)
                    content.put(isPdf(f) ? J.obj("type", "input_file", "filename", "lampiran.pdf", "file_data", dataUrl(f))
                            : J.obj("type", "input_image", "image_url", dataUrl(f)));
                input.put(J.obj("role", "user", "content", content));
            } else if (m.role.equals("assistant")) {
                if (!m.text.isEmpty())
                    input.put(J.obj("type", "message", "role", "assistant", "content", new JSONArray().put(J.obj("type", "output_text", "text", m.text))));
                for (ToolCall c : m.calls)
                    input.put(J.obj("type", "function_call", "call_id", c.id, "name", c.name, "arguments", c.args.toString()));
            } else input.put(J.obj("type", "function_call_output", "call_id", m.callId, "output", m.text));
        }
        JSONObject body = J.obj("model", o.model, "instructions", o.system, "input", input, "stream", true, "store", false);
        if (o.tools.length() > 0) {
            JSONArray tools = new JSONArray();
            for (JSONObject t : J.list(o.tools)) tools.put(J.put(J.copy(t), "type", "function"));
            J.put(body, "tools", tools);
        }
        if (o.sessionId != null) J.put(body, "prompt_cache_key", o.sessionId);
        if (!o.thinking.equals("off") && !o.mode.equals("none")) J.put(body, "reasoning", J.obj("effort", effort(o), "summary", "auto"));
        Turn turn = new Turn();
        stream(o, url, bearer(o), body, dropRefused(body), v -> {
            switch (J.str(v, "type")) {
                case "response.output_text.delta":
                    turn.text.append(J.str(v, "delta"));
                    o.onText.accept(J.str(v, "delta"));
                    break;
                case "response.reasoning_summary_text.delta":
                case "response.reasoning_text.delta":
                    o.onThinking.accept(J.str(v, "delta"));
                    break;
                case "response.output_item.done":
                    JSONObject item = J.sub(v, "item");
                    if (J.str(item, "type").equals("function_call"))
                        turn.calls.add(new ToolCall(J.str(item, "call_id", J.str(item, "id")), J.str(item, "name"), J.str(item, "arguments", "{}")));
                    break;
                case "response.failed":
                case "error":
                    throw new IOException(J.str(o.provider, "name") + " error: " + errorText(J.sub(v, "response").length() > 0 ? J.sub(v, "response").toString() : v.toString()));
            }
        });
        return turn;
    }

    private static Turn anthropic(Ask o) throws Exception {
        String b = base(o);
        String url = b.endsWith("/messages") ? b : b.endsWith("/v1") ? b + "/messages" : b + "/v1/messages";
        JSONArray messages = new JSONArray();
        JSONArray results = null;
        for (Msg m : o.messages) {
            if (m.role.equals("tool")) {
                if (results == null) {
                    results = new JSONArray();
                    messages.put(J.obj("role", "user", "content", results));
                }
                results.put(J.obj("type", "tool_result", "tool_use_id", m.callId, "content", m.text));
                continue;
            }
            results = null;
            JSONArray content = new JSONArray();
            if (m.role.equals("user")) {
                for (String[] f : m.files)
                    content.put(J.obj("type", isPdf(f) ? "document" : "image", "source", J.obj("type", "base64", "media_type", f[0], "data", f[1])));
                content.put(J.obj("type", "text", "text", m.text));
            } else {
                for (int i = 0; m.thinking != null && i < m.thinking.length(); i++) content.put(m.thinking.opt(i));
                if (!m.text.isEmpty()) content.put(J.obj("type", "text", "text", m.text));
                for (ToolCall c : m.calls)
                    content.put(J.obj("type", "tool_use", "id", c.id, "name", c.name, "input", J.parse(c.args.toString())));
            }
            if (content.length() > 0) messages.put(J.obj("role", m.role, "content", content));
        }
        int budget = 0;
        if (o.mode.equals("budget") && !o.thinking.equals("off"))
            budget = o.thinking.equals("minimal") ? 1024 : o.thinking.equals("low") ? 2048 : o.thinking.equals("medium") ? 6144 : o.thinking.equals("high") ? 12288 : 16384;
        boolean adaptive = !o.thinking.equals("off") && (o.mode.equals("adaptive") || o.mode.equals("effort"));
        JSONObject body = J.obj("model", o.model, "max_tokens", adaptive ? 24576 : budget > 0 ? budget + 8192 : 8192, "system", o.system, "messages", messages, "stream", true);
        if (o.tools.length() > 0) {
            JSONArray tools = new JSONArray();
            for (JSONObject t : J.list(o.tools))
                tools.put(J.obj("name", t.opt("name"), "description", t.opt("description"), "input_schema", t.opt("parameters")));
            J.put(body, "tools", tools);
        }
        if (budget > 0) J.put(body, "thinking", J.obj("type", "enabled", "budget_tokens", budget));
        if (adaptive) {
            J.put(body, "thinking", J.obj("type", "adaptive", "display", "summarized"));
            J.put(body, "output_config", J.obj("effort", o.thinking.equals("minimal") ? "low" : o.thinking));
        }
        JSONObject headers = J.obj("anthropic-version", "2023-06-01", "x-api-key", J.str(o.provider, "api_key"));
        if (budget > 0) J.put(headers, "anthropic-beta", "interleaved-thinking-2025-05-14");
        Turn turn = new Turn();
        TreeMap<Integer, ToolCall> calls = new TreeMap<>();
        TreeMap<Integer, JSONObject> thoughts = new TreeMap<>();
        stream(o, url, headers, body, (status, text) -> {
            if (status != 400) return false;
            JSONObject thinking = body.optJSONObject("thinking");
            if (thinking != null && J.str(thinking, "type").equals("enabled") && text.contains("budget_tokens")) {
                J.put(body, "thinking", J.obj("type", "adaptive"));
                return true;
            }
            if (thinking != null && thinking.has("display") && text.contains("display")) {
                thinking.remove("display");
                return true;
            }
            return false;
        }, v -> {
            String type = J.str(v, "type");
            int index = v.optInt("index");
            if (type.equals("content_block_start")) {
                JSONObject block = J.sub(v, "content_block");
                if (J.str(block, "type").equals("tool_use"))
                    calls.put(index, new ToolCall(J.str(block, "id"), J.str(block, "name"), ""));
                if (J.str(block, "type").endsWith("thinking")) thoughts.put(index, J.copy(block));
            } else if (type.equals("content_block_delta")) {
                JSONObject d = J.sub(v, "delta");
                String kind = J.str(d, "type");
                if (kind.equals("text_delta")) {
                    turn.text.append(J.str(d, "text"));
                    o.onText.accept(J.str(d, "text"));
                } else if (kind.equals("thinking_delta")) {
                    JSONObject block = thoughts.get(index);
                    if (block != null) J.put(block, "thinking", J.str(block, "thinking") + J.str(d, "thinking"));
                    o.onThinking.accept(J.str(d, "thinking"));
                } else if (kind.equals("signature_delta")) {
                    JSONObject block = thoughts.get(index);
                    if (block != null) J.put(block, "signature", J.str(block, "signature") + J.str(d, "signature"));
                } else if (kind.equals("input_json_delta") && calls.containsKey(index))
                    calls.get(index).args.append(J.str(d, "partial_json"));
            } else if (type.equals("error")) throw new IOException(J.str(o.provider, "name") + " error: " + errorText(v.toString()));
        });
        for (JSONObject block : thoughts.values()) turn.thinking.put(block);
        turn.calls.addAll(calls.values());
        return turn;
    }

    private static Turn gemini(Ask o) throws Exception {
        String url = base(o) + "/models/" + o.model.replaceFirst("^models/", "") + ":streamGenerateContent?alt=sse";
        JSONArray contents = new JSONArray();
        JSONArray results = null;
        for (Msg m : o.messages) {
            if (m.role.equals("tool")) {
                if (results == null) {
                    results = new JSONArray();
                    contents.put(J.obj("role", "user", "parts", results));
                }
                results.put(J.obj("functionResponse", J.obj("name", m.name, "response", J.obj("output", m.text))));
                continue;
            }
            results = null;
            JSONArray parts = new JSONArray();
            if (!m.text.isEmpty()) parts.put(J.obj("text", m.text));
            for (String[] f : m.files) parts.put(J.obj("inlineData", J.obj("mimeType", f[0], "data", f[1])));
            for (ToolCall c : m.calls) {
                JSONObject part = J.obj("functionCall", J.obj("name", c.name, "args", J.parse(c.args.toString())));
                if (c.signature != null) J.put(part, "thoughtSignature", c.signature);
                parts.put(part);
            }
            if (parts.length() > 0) contents.put(J.obj("role", m.role.equals("assistant") ? "model" : "user", "parts", parts));
        }
        JSONObject config = new JSONObject();
        if (!o.thinking.equals("off") && o.mode.equals("level"))
            J.put(config, "thinkingConfig", J.obj("thinkingLevel", effort(o), "includeThoughts", true));
        if (!o.thinking.equals("off") && o.mode.equals("budget")) {
            int budget = o.thinking.equals("minimal") ? 512 : o.thinking.equals("low") ? 1024 : o.thinking.equals("medium") ? 4096 : 8192;
            J.put(config, "thinkingConfig", J.obj("thinkingBudget", budget, "includeThoughts", true));
        }
        JSONObject body = J.obj("systemInstruction", J.obj("parts", new JSONArray().put(J.obj("text", o.system))), "contents", contents, "generationConfig", config);
        if (o.tools.length() > 0) {
            JSONArray tools = new JSONArray();
            for (JSONObject t : J.list(o.tools))
                tools.put(J.sub(J.sub(t, "parameters"), "properties").length() > 0 ? t : J.obj("name", t.opt("name"), "description", t.opt("description")));
            J.put(body, "tools", new JSONArray().put(J.obj("functionDeclarations", tools)));
        }
        Turn turn = new Turn();
        stream(o, url, J.obj("x-goog-api-key", J.str(o.provider, "api_key")), body, null, v -> {
            if (v.has("error")) throw new IOException("Gemini error: " + errorText(v.toString()));
            JSONObject candidate = J.arr(v, "candidates").optJSONObject(0);
            for (JSONObject p : J.list(J.sub(candidate, "content"), "parts")) {
                if (p.has("text")) {
                    if (p.optBoolean("thought")) o.onThinking.accept(J.str(p, "text"));
                    else {
                        turn.text.append(J.str(p, "text"));
                        o.onText.accept(J.str(p, "text"));
                    }
                }
                JSONObject function = p.optJSONObject("functionCall");
                if (function != null) {
                    ToolCall call = new ToolCall(Db.id("call"), J.str(function, "name"), J.sub(function, "args").toString());
                    call.signature = p.isNull("thoughtSignature") ? null : p.optString("thoughtSignature");
                    turn.calls.add(call);
                }
            }
        });
        return turn;
    }
}
