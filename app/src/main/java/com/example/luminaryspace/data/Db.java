package com.example.luminaryspace.data;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import org.json.JSONObject;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

public final class Db {
    public static final String[] COLLECTIONS = {
            "courses", "materials", "page_chunks", "roadmap_items", "deadlines", "bookmarks", "notes",
            "flashcard_decks", "flashcards", "quiz_sets", "quiz_attempts", "study_sessions", "session_messages",
            "session_attachments", "study_plan_tasks", "course_schedules", "grade_components", "study_time_logs",
            "ai_providers", "prefs", "note_versions"
    };

    private static final Map<String, Map<String, JSONObject>> cache = new ConcurrentHashMap<>();
    private static final List<ListenerRegistration> listeners = new ArrayList<>();
    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private static SharedPreferences prefs;
    private static SQLiteDatabase local;
    private static boolean cloud;

    private Db() {
    }

    public static void init(Context context) {
        prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE);
        cloud = !FirebaseApp.getApps(context).isEmpty();
        if (!cloud) {
            local = context.openOrCreateDatabase("luminary.db", Context.MODE_PRIVATE, null);
            local.execSQL("CREATE TABLE IF NOT EXISTS docs (uid TEXT, col TEXT, id TEXT, json TEXT, PRIMARY KEY (uid, col, id))");
        }
    }

    public static boolean cloud() {
        return cloud;
    }

    public static String userId() {
        if (cloud) {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            return user == null ? null : user.getUid();
        }
        return prefs.getString("session", null);
    }

    public static String username() {
        if (cloud) {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null) return "";
            String name = user.getDisplayName();
            return name != null && !name.isEmpty() ? name : String.valueOf(user.getEmail()).split("@")[0];
        }
        return prefs.getString("name:" + userId(), "");
    }

    private static String email(String name) {
        return name.contains("@") ? name : name.toLowerCase().replaceAll("[^a-z0-9._-]", "") + "@luminary.local";
    }

    private static String hash(String text) {
        try {
            StringBuilder out = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(text.getBytes("UTF-8")))
                out.append(String.format("%02x", b));
            return out.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static void register(String name, String password) throws Exception {
        name = name.trim();
        if (name.length() < 3) throw new Exception("Nama pengguna minimal 3 karakter.");
        if (password.length() < 8) throw new Exception("Password minimal 8 karakter.");
        if (cloud) {
            FirebaseAuth auth = FirebaseAuth.getInstance();
            try {
                Tasks.await(auth.createUserWithEmailAndPassword(email(name), password));
                Tasks.await(auth.getCurrentUser().updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name.split("@")[0]).build()));
            } catch (Exception e) {
                throw friendly(e);
            }
            return;
        }
        String key = "user:" + name.toLowerCase();
        if (prefs.contains(key)) throw new Exception("Nama pengguna sudah dipakai.");
        String id = id("usr");
        prefs.edit().putString(key, id + ":" + hash(id + password)).putString("name:" + id, name).putString("session", id).commit();
    }

    public static void login(String name, String password) throws Exception {
        name = name.trim();
        if (cloud) {
            try {
                Tasks.await(FirebaseAuth.getInstance().signInWithEmailAndPassword(email(name), password));
            } catch (Exception e) {
                throw friendly(e);
            }
            return;
        }
        String stored = prefs.getString("user:" + name.toLowerCase(), "");
        int at = stored.indexOf(':');
        if (at < 0 || !stored.substring(at + 1).equals(hash(stored.substring(0, at) + password)))
            throw new Exception("Nama pengguna atau password salah.");
        prefs.edit().putString("session", stored.substring(0, at)).commit();
    }

    private static Exception friendly(Exception e) {
        String text = String.valueOf(e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        if (text.contains("already in use")) return new Exception("Nama pengguna sudah dipakai.");
        if (text.contains("credential") || text.contains("password is invalid") || text.contains("no user record"))
            return new Exception("Nama pengguna atau password salah.");
        if (text.contains("CONFIGURATION_NOT_FOUND") || text.contains("not allowed"))
            return new Exception("Aktifkan metode Email/Password di Firebase Console > Authentication.");
        return new Exception(text);
    }

    public static void logout() {
        for (ListenerRegistration listener : listeners) listener.remove();
        listeners.clear();
        cache.clear();
        if (cloud) FirebaseAuth.getInstance().signOut();
        else prefs.edit().remove("session").commit();
    }

    private static String path(String col) {
        return "users/" + userId() + "/" + col;
    }

    public static synchronized void open() throws Exception {
        if (!cache.isEmpty()) return;
        if (!cloud) {
            for (String col : COLLECTIONS) cache.put(col, new ConcurrentHashMap<>());
            try (Cursor c = local.rawQuery("SELECT col, id, json FROM docs WHERE uid = ?", new String[]{userId()})) {
                while (c.moveToNext()) {
                    Map<String, JSONObject> map = cache.get(c.getString(0));
                    if (map != null) map.put(c.getString(1), J.parse(c.getString(2)));
                }
            }
            return;
        }
        CountDownLatch ready = new CountDownLatch(COLLECTIONS.length);
        AtomicReference<String> failure = new AtomicReference<>();
        for (String col : COLLECTIONS) {
            Map<String, JSONObject> map = new ConcurrentHashMap<>();
            cache.put(col, map);
            boolean[] first = {true};
            listeners.add(FirebaseFirestore.getInstance().collection(path(col)).addSnapshotListener(io, (snapshot, error) -> {
                if (error != null) failure.set(error.getCode().name());
                else {
                    for (DocumentChange change : snapshot.getDocumentChanges()) {
                        String id = change.getDocument().getId();
                        if (change.getType() == DocumentChange.Type.REMOVED) map.remove(id);
                        else map.put(id, J.parse(String.valueOf(change.getDocument().getString("j"))));
                    }
                }
                if (first[0]) {
                    first[0] = false;
                    ready.countDown();
                }
            }));
        }
        boolean done = ready.await(25, TimeUnit.SECONDS);
        if (failure.get() != null || !done) {
            for (ListenerRegistration listener : listeners) listener.remove();
            listeners.clear();
            cache.clear();
            throw new Exception("PERMISSION_DENIED".equals(failure.get())
                    ? "Firestore menolak akses. Pasang firestore.rules dari project."
                    : "Gagal memuat data dari Firestore" + (failure.get() == null ? " (koneksi lambat?)" : ": " + failure.get()));
        }
    }

    private static Map<String, JSONObject> map(String col) {
        Map<String, JSONObject> map = cache.get(col);
        return map == null ? new ConcurrentHashMap<>() : map;
    }

    public static List<JSONObject> all(String col, Predicate<JSONObject> where) {
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject row : map(col).values())
            if (where == null || where.test(row)) out.add(col.equals("page_chunks") ? row : J.copy(row));
        return out;
    }

    public static List<JSONObject> all(String col) {
        return all(col, null);
    }

    public static List<JSONObject> where(String col, String key, String value) {
        return all(col, row -> value.equals(row.optString(key)));
    }

    public static JSONObject get(String col, String id) {
        JSONObject row = id == null ? null : map(col).get(id);
        return row == null ? null : J.copy(row);
    }

    public static JSONObject put(String col, JSONObject row) {
        String id = J.str(row, "id");
        String text = row.toString();
        map(col).put(id, J.parse(text));
        if (cloud) {
            FirebaseFirestore.getInstance().collection(path(col)).document(id).set(java.util.Collections.singletonMap("j", text));
        } else {
            String uid = userId();
            io.execute(() -> {
                ContentValues values = new ContentValues();
                values.put("uid", uid);
                values.put("col", col);
                values.put("id", id);
                values.put("json", text);
                local.insertWithOnConflict("docs", null, values, SQLiteDatabase.CONFLICT_REPLACE);
            });
        }
        return row;
    }

    public static JSONObject patch(String col, String id, Object... pairs) {
        JSONObject row = get(col, id);
        if (row == null) return null;
        for (int i = 0; i + 1 < pairs.length; i += 2) J.put(row, (String) pairs[i], pairs[i + 1]);
        return put(col, row);
    }

    public static void delete(String col, String id) {
        map(col).remove(id);
        if (cloud) FirebaseFirestore.getInstance().collection(path(col)).document(id).delete();
        else {
            String uid = userId();
            io.execute(() -> local.delete("docs", "uid = ? AND col = ? AND id = ?", new String[]{uid, col, id}));
        }
    }

    public static void deleteWhere(String col, Predicate<JSONObject> where) {
        for (JSONObject row : all(col, where)) delete(col, J.str(row, "id"));
    }

    public static String id(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }
}
