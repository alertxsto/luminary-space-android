package com.example.luminaryspace.ai;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import okhttp3.Response;

public final class Providers {
    private Providers() {
    }

    public static final String[] KINDS = {"openai", "openai_responses", "anthropic", "gemini"};

    private static final String[][] BUILTINS = {
            {"prv_openai", "openai", "OpenAI", "openai", "https://api.openai.com/v1", "gpt-5.4,gpt-5.4-mini,gpt-4.1,o4-mini"},
            {"prv_anthropic", "anthropic", "Anthropic", "anthropic", "https://api.anthropic.com", "claude-sonnet-5-5,claude-opus-5-5,claude-haiku-5-5"},
            {"prv_gemini", "gemini", "Google Gemini", "gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-pro,gemini-2.5-flash,gemini-2.0-flash"},
            {"prv_openrouter", "openrouter", "OpenRouter", "openai", "https://openrouter.ai/api/v1", "anthropic/claude-sonnet-4.5,openai/gpt-5.4,google/gemini-2.5-flash,deepseek/deepseek-r1:free"},
    };

    public static List<JSONObject> list() {
        for (String[] b : BUILTINS) {
            if (Db.get("ai_providers", b[0]) != null) continue;
            JSONArray models = new JSONArray();
            for (String model : b[5].split(",")) models.put(J.obj("id", model));
            Db.put("ai_providers", J.obj("id", b[0], "slug", b[1], "name", b[2], "kind", b[3], "base_url", b[4], "api_key", "",
                    "models", models, "enabled", false, "is_builtin", true, "created_at", 0));
        }
        List<JSONObject> rows = Db.all("ai_providers");
        rows.sort((a, b) -> {
            int builtin = Boolean.compare(b.optBoolean("is_builtin"), a.optBoolean("is_builtin"));
            return builtin != 0 ? builtin : J.str(a, "name").compareToIgnoreCase(J.str(b, "name"));
        });
        return rows;
    }

    private static boolean local(String url) {
        return url.matches(".*(127\\.0\\.0\\.1|localhost|10\\.0\\.2\\.2|192\\.168\\.).*");
    }

    public static boolean ready(JSONObject p) {
        return p.optBoolean("enabled") && (!J.str(p, "api_key").isEmpty() || local(J.str(p, "base_url")));
    }

    public static List<JSONObject> remoteModels(JSONObject p) throws IOException {
        String base = J.str(p, "base_url").replaceAll("/+$", "");
        String key = J.str(p, "api_key");
        String url;
        JSONObject headers = new JSONObject();
        if (J.str(p, "kind").equals("gemini")) {
            url = base + "/models?pageSize=200";
            J.put(headers, "x-goog-api-key", key);
        } else if (J.str(p, "kind").equals("anthropic")) {
            url = base.endsWith("/v1") ? base + "/models" : base + "/v1/models?limit=100";
            J.put(headers, "x-api-key", key);
            J.put(headers, "anthropic-version", "2023-06-01");
        } else {
            url = base.endsWith("/models") ? base : base + "/models";
            if (!key.isEmpty()) J.put(headers, "Authorization", "Bearer " + key);
        }
        try (Response response = Net.CLIENT.newCall(Net.request(url, headers).build()).execute()) {
            String text = response.body().string();
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code() + ": " + Llm.errorText(text));
            JSONObject body = J.parse(text);
            JSONArray items = text.trim().startsWith("[") ? J.parseArray(text) : body.has("data") ? J.arr(body, "data") : J.arr(body, "models");
            List<JSONObject> out = new ArrayList<>();
            for (JSONObject m : J.list(items)) {
                JSONArray methods = m.optJSONArray("supportedGenerationMethods");
                if (methods != null && !methods.toString().contains("generateContent")) continue;
                String id = J.str(m, "id", J.str(m, "name")).replaceFirst("^models/", "");
                if (id.isEmpty() || id.matches("(?i).*(embed|rerank|whisper|tts|dall-e|imagen|moderation|transcribe|speech|audio|babbage|davinci).*")) continue;
                out.add(J.obj("id", id));
            }
            return out;
        }
    }

    public static boolean seesImages(String id) {
        return id.toLowerCase(Locale.ROOT).matches(".*(gpt-4|gpt-5|claude|gemini|vision|vl|pixtral|o4|o3).*");
    }

    public static boolean readsPdf(String id) {
        return id.toLowerCase(Locale.ROOT).matches(".*(claude|gemini|gpt-4o|gpt-4\\.1|gpt-5|o3|o4).*");
    }

    public static String thinkingMode(JSONObject p, String id) {
        String model = id.toLowerCase(Locale.ROOT);
        switch (J.str(p, "kind")) {
            case "anthropic":
                return model.matches(".*(fable|mythos|opus-4-[678]|opus-5|sonnet-4-6|sonnet-5|haiku-5).*") ? "adaptive" : "budget";
            case "gemini":
                return model.contains("2.5") ? "budget" : model.contains("gemini-3") ? "level" : "none";
            case "openai_responses":
                return "effort";
            default:
                return model.matches(".*(o1|o3|o4|gpt-5).*") || J.str(p, "slug").equals("openrouter") ? "effort" : "none";
        }
    }

    public static List<String[]> models() {
        List<String[]> out = new ArrayList<>();
        for (JSONObject p : list())
            if (ready(p))
                for (JSONObject m : J.list(p, "models"))
                    out.add(new String[]{J.str(p, "id"), J.str(m, "id"), J.str(p, "name")});
        return out;
    }

    public static String[] resolve(String providerId, String modelId) throws Exception {
        List<String[]> usable = models();
        if (usable.isEmpty())
            throw new Exception("Belum ada provider AI yang aktif. Buka Setelan lalu isi API key.");
        for (String[] m : usable) if (m[0].equals(providerId) && m[1].equals(modelId)) return m;
        for (String[] m : usable) if (m[0].equals(providerId)) return m;
        return usable.get(0);
    }
}
