package com.example.luminaryspace.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class J {
    private J() {
    }

    public static JSONObject obj(Object... pairs) {
        JSONObject o = new JSONObject();
        for (int i = 0; i + 1 < pairs.length; i += 2) put(o, (String) pairs[i], pairs[i + 1]);
        return o;
    }

    public static JSONObject put(JSONObject o, String key, Object value) {
        try {
            if (value instanceof List) value = new JSONArray((List<?>) value);
            o.put(key, value == null ? JSONObject.NULL : value);
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
        return o;
    }

    public static JSONObject parse(String text) {
        try {
            return new JSONObject(text);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    public static JSONArray parseArray(String text) {
        try {
            return new JSONArray(text);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    public static JSONObject copy(JSONObject o) {
        return parse(o.toString());
    }

    public static String str(JSONObject o, String key) {
        return o == null || o.isNull(key) ? "" : o.optString(key);
    }

    public static String str(JSONObject o, String key, String fallback) {
        String value = str(o, key).trim();
        return value.isEmpty() ? fallback : value;
    }

    public static int num(JSONObject o, String key) {
        return o == null ? 0 : o.optInt(key);
    }

    public static long time(JSONObject o, String key) {
        return o == null ? 0 : o.optLong(key);
    }

    public static double dec(JSONObject o, String key, double fallback) {
        return o == null ? fallback : o.optDouble(key, fallback);
    }

    public static boolean bool(JSONObject o, String key) {
        return o != null && (o.optBoolean(key) || o.optInt(key) != 0);
    }

    public static JSONArray arr(JSONObject o, String key) {
        JSONArray a = o == null ? null : o.optJSONArray(key);
        return a == null ? new JSONArray() : a;
    }

    public static JSONObject sub(JSONObject o, String key) {
        JSONObject a = o == null ? null : o.optJSONObject(key);
        return a == null ? new JSONObject() : a;
    }

    public static List<JSONObject> list(JSONArray a) {
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(o);
        }
        return out;
    }

    public static List<JSONObject> list(JSONObject o, String key) {
        return list(arr(o, key));
    }

    public static List<String> strings(JSONArray a) {
        List<String> out = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    public static JSONArray array(Iterable<?> items) {
        JSONArray a = new JSONArray();
        for (Object item : items) a.put(item);
        return a;
    }
}
