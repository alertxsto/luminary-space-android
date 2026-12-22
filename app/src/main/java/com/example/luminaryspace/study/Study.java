package com.example.luminaryspace.study;

import com.example.luminaryspace.ai.Net;
import com.example.luminaryspace.data.Blobs;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Study {
    private Study() {
    }

    public static final String[] KINDS = {"uts", "uas", "tugas", "kuis", "lainnya"};
    public static final String[] COLORS = {"#3B82F6", "#8B5CF6", "#EC4899", "#EF4444", "#F59E0B", "#10B981", "#14B8A6", "#64748B"};
    private static final int TEXT_PAGE = 2500;

    public static long now() {
        return System.currentTimeMillis();
    }

    public static String today() {
        return date(now());
    }

    public static String date(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms));
    }

    public static int daysUntil(String day) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            return (int) Math.round((format.parse(day).getTime() - format.parse(today()).getTime()) / 86_400_000.0);
        } catch (Exception e) {
            return Integer.MAX_VALUE;
        }
    }

    public static <T extends Comparable<T>> List<JSONObject> sort(List<JSONObject> rows, java.util.function.Function<JSONObject, T> key, boolean descending) {
        Comparator<JSONObject> order = Comparator.comparing(key);
        rows.sort(descending ? order.reversed() : order);
        return rows;
    }

    public static List<JSONObject> newestFirst(List<JSONObject> rows, String key) {
        return sort(rows, r -> r.optLong(key), true);
    }

    public static List<JSONObject> of(String col, String courseId) {
        return Db.where(col, "course_id", courseId);
    }

    public static List<JSONObject> courses() {
        return newestFirst(Db.all("courses"), "updated_at");
    }

    public static JSONObject saveCourse(String id, JSONObject fields) {
        JSONObject row = id == null ? J.obj("id", Db.id("crs"), "created_at", now(), "color", COLORS[0], "credits", 3) : Db.get("courses", id);
        for (java.util.Iterator<String> it = fields.keys(); it.hasNext(); ) {
            String key = it.next();
            J.put(row, key, fields.opt(key));
        }
        J.put(row, "updated_at", now());
        Db.put("courses", row);
        if (id == null) newSession(J.str(row, "id"));
        return row;
    }

    public static void deleteCourse(String id) {
        for (JSONObject m : of("materials", id)) deleteMaterial(J.str(m, "id"));
        for (JSONObject a : of("session_attachments", id)) Blobs.delete(J.str(a, "id"));
        for (JSONObject s : of("study_sessions", id)) deleteSession(J.str(s, "id"));
        for (String col : new String[]{"page_chunks", "roadmap_items", "deadlines", "bookmarks", "notes", "flashcard_decks", "flashcards",
                "quiz_sets", "quiz_attempts", "session_attachments", "study_plan_tasks", "course_schedules", "grade_components", "note_versions"})
            Db.deleteWhere(col, r -> id.equals(r.optString("course_id")));
        Db.delete("courses", id);
    }

    public static int dueCards(String courseId) {
        long t = now();
        return Db.all("flashcards", c -> (courseId == null || courseId.equals(c.optString("course_id"))) && c.optLong("next_review_at") <= t).size();
    }

    public static boolean isPdf(JSONObject material) {
        return J.str(material, "filename").toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    public static List<JSONObject> materials(String courseId) {
        return newestFirst(of("materials", courseId), "created_at");
    }

    public static String cleanName(String raw, String fallback) {
        String name = String.valueOf(raw);
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).replaceAll("[^\\p{L}\\p{N}_. ()\\[\\]-]", "_").trim();
        return name.isEmpty() ? fallback : name;
    }

    public static String extension(String name) {
        int at = name.lastIndexOf('.');
        return at < 0 ? "" : name.substring(at).toLowerCase(Locale.ROOT);
    }

    public static JSONObject addMaterial(String courseId, InputStream in, String filename, String title, String category, boolean autoIndex, String sourceUrl) throws Exception {
        String name = cleanName(filename, "materi.pdf");
        String ext = extension(name);
        if (!Arrays.asList(".pdf", ".md", ".txt").contains(ext)) {
            in.close();
            throw new Exception("Format tidak didukung (" + name + "). Gunakan PDF, MD, atau TXT.");
        }
        String id = Db.id("mat");
        File file = Blobs.save(id, in);
        JSONObject info = null;
        if (ext.equals(".pdf")) {
            try {
                info = Pdf.inspect(file);
            } catch (Exception unreadable) {
                Blobs.delete(id);
                throw new Exception(name + " tidak bisa dibaca sebagai PDF.");
            }
        }
        JSONObject row = J.obj("id", id, "course_id", courseId, "title", title == null || title.trim().isEmpty() ? name.substring(0, name.length() - ext.length()) : title.trim(),
                "filename", name, "category", category == null || category.isEmpty() ? "slide" : category, "size_bytes", file.length(),
                "page_count", info == null ? 0 : info.optInt("page_count"), "toc", J.arr(info, "toc"), "last_page", 1,
                "source_url", sourceUrl, "index_status", "stored", "created_at", now());
        Db.put("materials", row);
        if (autoIndex) {
            try {
                index(id);
            } catch (Exception noText) {
            }
        }
        Db.patch("courses", courseId, "updated_at", now());
        return Db.get("materials", id);
    }

    public static int index(String materialId) throws Exception {
        JSONObject material = Db.get("materials", materialId);
        File file = Blobs.load(materialId);
        if (material == null || file == null) throw new Exception("File materi belum ada di perangkat ini.");
        List<String> pages = new ArrayList<>();
        if (isPdf(material)) pages = Pdf.pages(file, 1, Integer.MAX_VALUE, null);
        else {
            String text = read(file);
            for (int i = 0; i < text.length(); i += 3000) pages.add(text.substring(i, Math.min(text.length(), i + 3000)));
        }
        Db.deleteWhere("page_chunks", c -> materialId.equals(c.optString("material_id")));
        JSONObject chunk = new JSONObject();
        int size = 0, filled = 0;
        for (int i = 0; i < pages.size(); i++) {
            String text = pages.get(i);
            if (text.isEmpty()) continue;
            filled++;
            text = text.substring(0, Math.min(20_000, text.length()));
            if (size + text.length() > 150_000) {
                putChunk(material, chunk);
                chunk = new JSONObject();
                size = 0;
            }
            J.put(chunk, String.valueOf(i + 1), text);
            size += text.length();
        }
        if (filled == 0) {
            Db.patch("materials", materialId, "index_status", "error");
            throw new Exception("Tidak ada teks yang bisa diekstrak (PDF hasil scan?).");
        }
        putChunk(material, chunk);
        Db.patch("materials", materialId, "index_status", "indexed", "page_count", pages.size());
        return filled;
    }

    private static void putChunk(JSONObject material, JSONObject pages) {
        if (pages.length() > 0)
            Db.put("page_chunks", J.obj("id", Db.id("chk"), "material_id", J.str(material, "id"), "course_id", J.str(material, "course_id"), "pages", pages));
    }

    public static String read(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            Blobs.copy(in, out);
            return out.toString("UTF-8");
        }
    }

    public static JSONObject readPages(File file, boolean pdf, int start, int end) throws IOException {
        JSONArray pages = new JSONArray();
        int total;
        if (pdf) {
            int[] count = {0};
            List<String> texts = Pdf.pages(file, start, end, count);
            total = count[0];
            for (int i = 0; i < texts.size(); i++) pages.put(J.obj("page", start + i, "text", texts.get(i)));
        } else {
            String text = read(file);
            total = Math.max(1, (int) Math.ceil(text.length() / (double) TEXT_PAGE));
            for (int p = start; p <= Math.min(end, total); p++)
                pages.put(J.obj("page", p, "text", text.substring((p - 1) * TEXT_PAGE, Math.min(text.length(), p * TEXT_PAGE))));
        }
        return J.obj("page_count", total, "start_page", start, "end_page", Math.min(end, total), "pages", pages);
    }

    public static List<JSONObject> searchPages(String query, String courseId, List<String> materialIds, int limit) {
        List<String> terms = new ArrayList<>();
        Matcher m = Pattern.compile("[\\p{L}\\p{N}]{2,}").matcher(query.toLowerCase(Locale.ROOT));
        while (m.find()) terms.add(m.group());
        List<JSONObject> hits = new ArrayList<>();
        if (terms.isEmpty()) return hits;
        for (JSONObject chunk : Db.all("page_chunks", c -> (courseId == null || courseId.equals(c.optString("course_id")))
                && (materialIds == null || materialIds.isEmpty() || materialIds.contains(c.optString("material_id"))))) {
            JSONObject material = Db.get("materials", chunk.optString("material_id"));
            if (material == null) continue;
            JSONObject pages = J.sub(chunk, "pages");
            for (java.util.Iterator<String> it = pages.keys(); it.hasNext(); ) {
                String number = it.next();
                String content = pages.optString(number);
                String lower = content.toLowerCase(Locale.ROOT);
                int matched = 0, score = 0, first = -1;
                for (String term : terms) {
                    int count = 0;
                    for (int at = lower.indexOf(term); at >= 0; at = lower.indexOf(term, at + term.length())) {
                        if (first < 0) first = at;
                        count++;
                    }
                    if (count > 0) {
                        matched++;
                        score += Math.min(count, 10);
                    }
                }
                if (matched == 0) continue;
                int from = Math.max(0, Math.min(first - 80, content.length()));
                String snippet = content.substring(from, Math.min(content.length(), from + 220)).replaceAll("\\s+", " ");
                hits.add(J.obj("material_id", material.optString("id"), "course_id", chunk.optString("course_id"), "page_num", Integer.parseInt(number),
                        "material_title", material.optString("title"), "snippet", (from > 0 ? "…" : "") + snippet + "…", "rank", matched * 100 + score));
            }
        }
        newestFirst(hits, "rank");
        return new ArrayList<>(hits.subList(0, Math.min(limit, hits.size())));
    }

    public static void deleteMaterial(String id) {
        Db.deleteWhere("page_chunks", c -> id.equals(c.optString("material_id")));
        Db.deleteWhere("bookmarks", b -> id.equals(b.optString("material_id")));
        Blobs.delete(id);
        Db.delete("materials", id);
    }

    public static JSONObject fromUrl(String courseId, String url, String title, String category, boolean allowWebpage, boolean autoIndex) throws Exception {
        if (!url.matches("(?i)^https?://.+")) throw new Exception("URL wajib diawali http:// atau https://");
        File temp = Net.download(url, 60L * 1024 * 1024);
        try {
            byte[] head = new byte[5];
            try (InputStream in = new FileInputStream(temp)) {
                if (in.read(head) < 5) throw new Exception("File kosong.");
            }
            String name = url.replaceAll("[?#].*", "");
            name = name.substring(name.lastIndexOf('/') + 1);
            if (new String(head, StandardCharsets.US_ASCII).equals("%PDF-")) {
                if (!name.toLowerCase(Locale.ROOT).endsWith(".pdf")) name = (title == null || title.isEmpty() ? "unduhan" : title) + ".pdf";
                return addMaterial(courseId, new FileInputStream(temp), name, title, category, autoIndex, url);
            }
            if (!allowWebpage) throw new Exception("Tautan ini bukan file PDF.");
            String html = read(temp);
            Matcher found = Pattern.compile("(?is)<title[^>]*>(.*?)</title>").matcher(html);
            String heading = title != null && !title.isEmpty() ? title : found.find() ? android.text.Html.fromHtml(found.group(1), 0).toString().trim() : "Halaman web";
            String body = android.text.Html.fromHtml(html.replaceAll("(?is)<(script|style|nav|footer|header|noscript|svg)\\b.*?</\\1>", " "), 0)
                    .toString().replace("￼", "").replaceAll("[ \\t]+", " ").replaceAll("\\n\\s*\\n+", "\n\n").trim();
            if (body.length() < 80) throw new Exception("Halaman itu tidak memuat teks yang bisa disimpan.");
            String markdown = "# " + heading + "\n\nSumber: " + url + "\n\n" + body.substring(0, Math.min(400_000, body.length()));
            String filename = heading.substring(0, Math.min(80, heading.length())).replace('/', '-') + ".md";
            return addMaterial(courseId, new java.io.ByteArrayInputStream(markdown.getBytes(StandardCharsets.UTF_8)), filename, heading, category, autoIndex, url);
        } finally {
            temp.delete();
        }
    }

    public static List<JSONObject> roadmap(String courseId) {
        return sort(of("roadmap_items", courseId), r -> r.optLong("sort_order"), false);
    }

    public static JSONObject addTopic(String courseId, JSONObject body) {
        long order = 0;
        for (JSONObject r : of("roadmap_items", courseId)) order = Math.max(order, r.optLong("sort_order"));
        String status = J.str(body, "status");
        return Db.put("roadmap_items", J.obj("id", Db.id("top"), "course_id", courseId, "title", J.str(body, "title", "Topik Baru"),
                "description", J.str(body, "description"), "status", status.equals("learning") || status.equals("mastered") ? status : "todo",
                "material_id", J.str(body, "material_id"), "page_start", J.num(body, "page_start"), "page_end", J.num(body, "page_end"),
                "sort_order", order + 1, "created_at", now(), "updated_at", now()));
    }

    public static List<JSONObject> deadlines(String courseId) {
        List<JSONObject> rows = courseId == null ? Db.all("deadlines") : of("deadlines", courseId);
        return sort(rows, r -> (r.optInt("done") == 0 ? "0" : "1") + r.optString("due_date"), false);
    }

    public static JSONObject addDeadline(String courseId, String title, String kind, String due, String notes) {
        return Db.put("deadlines", J.obj("id", Db.id("ddl"), "course_id", courseId, "title", title,
                "kind", Arrays.asList(KINDS).contains(kind) ? kind : "tugas", "due_date", due, "notes", notes, "done", 0, "created_at", now()));
    }

    public static List<JSONObject> notes(String courseId) {
        return sort(of("notes", courseId), n -> n.optInt("pinned") * 10_000_000_000_000L + n.optLong("updated_at"), true);
    }

    public static JSONObject addNote(String courseId, String title, String content, String by) {
        return Db.put("notes", J.obj("id", Db.id("note"), "course_id", courseId, "title", title.trim().isEmpty() ? "Catatan Baru" : title.trim(),
                "content", content, "pinned", 0, "created_by", by, "created_at", now(), "updated_at", now()));
    }

    public static JSONObject addQuiz(String courseId, String title, JSONArray questions, String by) {
        return Db.put("quiz_sets", J.obj("id", Db.id("qz"), "course_id", courseId, "title", title.isEmpty() ? "Kuis" : title,
                "questions", questions, "created_by", by, "created_at", now()));
    }

    public static void saveAttempt(JSONObject quiz, int score, int total, JSONObject answers) {
        Db.put("quiz_attempts", J.obj("id", Db.id("att"), "quiz_id", J.str(quiz, "id"), "course_id", J.str(quiz, "course_id"),
                "score", score, "total", total, "answers", answers, "created_at", now()));
    }

    public static void logStudy(String courseId, int minutes, String source) {
        if (minutes > 0)
            Db.put("study_time_logs", J.obj("id", Db.id("stl"), "course_id", courseId, "minutes", Math.min(480, minutes), "source", source, "created_at", now()));
    }

    public static JSONObject preferences() {
        JSONObject p = Db.get("prefs", "me");
        return p != null ? p : J.obj("id", "me", "default_thinking_level", "low");
    }

    public static List<JSONObject> sessions(String courseId) {
        return newestFirst(of("study_sessions", courseId), "updated_at");
    }

    public static JSONObject newSession(String courseId) {
        JSONObject p = preferences();
        return Db.put("study_sessions", J.obj("id", Db.id("ses"), "course_id", courseId, "title", "Sesi Baru", "study_mode", "tutor",
                "model_provider", J.str(p, "default_model_provider"), "model_id", J.str(p, "default_model_id"),
                "thinking_level", J.str(p, "default_thinking_level", "low"), "pinned_material_ids", new JSONArray(), "created_at", now(), "updated_at", now()));
    }

    public static void deleteSession(String id) {
        Db.deleteWhere("session_messages", m -> id.equals(m.optString("session_id")));
        Db.delete("study_sessions", id);
    }

    public static List<JSONObject> messages(String sessionId) {
        return sort(Db.where("session_messages", "session_id", sessionId), m -> m.optLong("created_at"), false);
    }

    public static JSONObject addDeck(String courseId, String title, String by) {
        return Db.put("flashcard_decks", J.obj("id", Db.id("dck"), "course_id", courseId, "title", title.trim().isEmpty() ? "Dek Baru" : title.trim(),
                "created_by", by, "created_at", now(), "updated_at", now()));
    }

    public static JSONObject newCard(JSONObject deck, String front, String back, String hint, String materialId, int page) {
        return Db.put("flashcards", J.obj("id", Db.id("crd"), "deck_id", J.str(deck, "id"), "course_id", J.str(deck, "course_id"),
                "front", front.trim(), "back", back.trim(), "hint", hint.trim(), "material_id", materialId, "page_num", page,
                "reps", 0, "interval_days", 0.0, "ease_factor", 2.5, "next_review_at", now(), "last_rating", "", "created_at", now()));
    }

    public static List<JSONObject> cards(String deckId) {
        return sort(Db.where("flashcards", "deck_id", deckId), c -> c.optLong("next_review_at"), false);
    }

    private static double round1(double n) {
        return Math.round(n * 10) / 10.0;
    }

    public static JSONObject schedule(JSONObject card, String rating) {
        int reps = J.num(card, "reps");
        double interval = J.dec(card, "interval_days", 0), ease = J.dec(card, "ease_factor", 2.5);
        if (ease <= 0) ease = 2.5;
        if (rating.equals("again")) {
            reps = 0;
            interval = 0.01;
            ease = Math.max(ease - 0.2, 1.3);
        } else if (rating.equals("hard")) {
            reps = Math.max(reps, 1);
            interval = interval <= 0 ? 1 : Math.max(round1(interval * 1.2), 1);
            ease = Math.max(ease - 0.1, 1.3);
        } else {
            reps++;
            interval = reps == 1 ? 1 : reps == 2 ? 4 : round1(interval * ease);
            if (rating.equals("easy")) {
                interval = round1(interval * 1.3);
                ease = Math.min(ease + 0.15, 3);
            }
        }
        return J.obj("reps", reps, "interval_days", interval, "ease_factor", Math.round(ease * 100) / 100.0,
                "next_review_at", now() + Math.round(interval * 86_400_000), "last_rating", rating);
    }

    public static void review(String cardId, String rating) {
        JSONObject card = Db.get("flashcards", cardId);
        if (card == null) return;
        JSONObject next = schedule(card, rating);
        Db.patch("flashcards", cardId, "reps", next.opt("reps"), "interval_days", next.opt("interval_days"), "ease_factor", next.opt("ease_factor"),
                "next_review_at", next.opt("next_review_at"), "last_rating", rating);
    }

    public static String intervalLabel(JSONObject card, String rating) {
        double days = J.dec(schedule(card, rating), "interval_days", 0);
        if (days < 1) return Math.max(1, Math.round(days * 1440)) + " mnt";
        return days >= 30 ? round1(days / 30) + " bln" : round1(days) + " hr";
    }

    public static int importCards(JSONObject deck, String text) {
        Set<String> seen = new HashSet<>();
        for (JSONObject c : cards(J.str(deck, "id"))) seen.add(frontKey(J.str(c, "front")));
        int added = 0;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String separator = line.contains("\t") ? "\t" : line.contains("::") ? "::" : line.contains(";") ? ";" : ",";
            String[] parts = line.split(Pattern.quote(separator), 3);
            if (parts.length < 2 || parts[0].trim().isEmpty() || parts[1].trim().isEmpty()) continue;
            if (parts[0].trim().equalsIgnoreCase("front") && parts[1].trim().equalsIgnoreCase("back")) continue;
            if (!seen.add(frontKey(parts[0]))) continue;
            newCard(deck, parts[0], parts[1], parts.length > 2 ? parts[2] : "", "", 0);
            added++;
        }
        return added;
    }

    public static String frontKey(String front) {
        return front.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static List<String[]> noteCards(String courseId) {
        List<String[]> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JSONObject note : notes(courseId)) {
            String[] lines = J.str(note, "content").split("\\n");
            String heading = J.str(note, "title");
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                Matcher title = Pattern.compile("^#{1,3}\\s+(.*)").matcher(line);
                Matcher definition = Pattern.compile("^(?:[-*]\\s+|\\d+\\.\\s*)?\\*\\*([^*]{2,60})\\*\\*\\s*[:—–-]\\s*(.{6,})$").matcher(line);
                String front = null, back = null;
                if (title.find()) {
                    heading = title.group(1).replaceAll("[*`]", "").trim();
                    StringBuilder body = new StringBuilder();
                    for (int j = i + 1; j < Math.min(lines.length, i + 7); j++) {
                        String next = lines[j].trim();
                        if (next.startsWith("#") || next.startsWith("```") || next.startsWith("$$") || (next.isEmpty() && body.length() > 0)) break;
                        if (!next.isEmpty()) body.append(body.length() > 0 ? " · " : "").append(next.replaceFirst("^(?:[-*]\\s+|\\d+\\.\\s*)", ""));
                    }
                    front = "Jelaskan inti dari \"" + heading + "\"";
                    back = body.toString();
                } else if (definition.find()) {
                    front = "Apa yang dimaksud dengan " + definition.group(1).trim() + "?";
                    back = definition.group(2).trim();
                } else if (line.startsWith("$$") && line.endsWith("$$") && line.length() > 4) {
                    front = "Tuliskan rumus untuk " + heading;
                    back = line;
                }
                if (front != null && back.length() >= 4 && seen.add(frontKey(front)))
                    out.add(new String[]{front.substring(0, Math.min(220, front.length())), back.substring(0, Math.min(420, back.length()))});
            }
        }
        return out;
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList("yang dan atau dari pada untuk dengan adalah akan dalam agar tidak bisa harus karena jika maka suatu lebih sangat the and for that with this from".split(" ")));

    private static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("[\\p{L}\\p{N}]{3,}").matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) if (!STOP.contains(m.group())) out.add(m.group());
        return out;
    }

    public static JSONObject gradeEssay(String answer, String reference) {
        answer = answer.trim();
        if (answer.isEmpty()) return J.obj("score", 0, "feedback", "Jawaban masih kosong.");
        List<String> terms = new ArrayList<>(new java.util.LinkedHashSet<>(tokens(reference)));
        terms = terms.subList(0, Math.min(10, terms.size()));
        Set<String> words = new HashSet<>(tokens(answer));
        List<String> missing = new ArrayList<>();
        int matched = 0;
        for (String term : terms)
            if (words.contains(term) || answer.toLowerCase(Locale.ROOT).contains(term)) matched++;
            else missing.add(term);
        double coverage = terms.isEmpty() ? Math.min(answer.length() / 80.0, 1) : matched / (double) terms.size();
        int score = (int) Math.min(100, Math.round((coverage * 0.85 + (answer.length() >= 60 ? 0.15 : answer.length() >= 25 ? 0.08 : 0)) * 100));
        String lost = String.join(", ", missing.subList(0, Math.min(5, missing.size())));
        String feedback = score >= 80 ? "Sangat baik! Poin kunci sudah tercakup."
                : lost.isEmpty() ? "Jawaban terlalu singkat, jelaskan lebih lengkap."
                : score >= 55 ? "Cukup baik, perkuat dengan menyebut: " + lost : "Masih perlu pendalaman. Poin yang terlewat: " + lost;
        return J.obj("score", score, "feedback", feedback);
    }

    public static int generatePlan(String courseId) {
        JSONObject course = Db.get("courses", courseId);
        JSONObject deadline = null;
        for (JSONObject d : deadlines(courseId))
            if (d.optInt("done") == 0) {
                deadline = d;
                break;
            }
        int days = 7;
        if (deadline != null) {
            int left = daysUntil(J.str(deadline, "due_date"));
            if (left != Integer.MAX_VALUE) days = Math.max(1, Math.min(14, left > 1 ? left - 1 : 1));
        }
        List<String[]> queue = new ArrayList<>();
        for (JSONObject t : roadmap(courseId))
            if (!J.str(t, "status").equals("mastered")) queue.add(new String[]{"Kuasai topik: " + J.str(t, "title"), "topic"});
        if (queue.isEmpty())
            for (JSONObject m : materials(courseId)) {
                queue.add(new String[]{"Baca & ringkas: " + J.str(m, "title"), "material"});
                if (queue.size() >= 6) break;
            }
        int due = dueCards(courseId);
        if (due > 0) queue.add(new String[]{"Review " + due + " flashcard jatuh tempo", "practice"});
        queue.add(new String[]{deadline != null ? "Latihan akhir untuk " + J.str(deadline, "title") : "Latihan ujian akhir " + J.str(course, "name"), "exam"});
        Db.deleteWhere("study_plan_tasks", t -> courseId.equals(t.optString("course_id")) && t.optInt("done") == 0);
        Calendar start = Calendar.getInstance();
        for (int i = 0; i < queue.size(); i++) {
            Calendar day = (Calendar) start.clone();
            day.add(Calendar.DATE, queue.size() == 1 ? 0 : Math.min(i * days / queue.size(), days - 1));
            Db.put("study_plan_tasks", J.obj("id", Db.id("pln"), "course_id", courseId, "day_date", date(day.getTimeInMillis()),
                    "title", queue.get(i)[0], "task_type", queue.get(i)[1], "done", 0, "created_at", now() + i));
        }
        return queue.size();
    }

    public static JSONObject focus() {
        Map<String, JSONObject> courses = new HashMap<>();
        for (JSONObject c : Db.all("courses")) courses.put(J.str(c, "id"), c);
        for (JSONObject d : deadlines(null)) {
            int left = daysUntil(J.str(d, "due_date"));
            if (d.optInt("done") == 0 && courses.containsKey(J.str(d, "course_id")) && left >= -7 && left <= 2)
                return J.obj("title", d.optString("title"), "course_id", d.optString("course_id"), "studio", "hub",
                        "reason", left < 0 ? "Sudah lewat " + -left + " hari dan belum dicentang selesai." : "Tenggatnya " + (left == 0 ? "hari ini" : left == 1 ? "besok" : left + " hari lagi") + ", jadi ini didahulukan.");
        }
        List<JSONObject> tasks = Db.all("study_plan_tasks", t -> t.optInt("done") == 0 && courses.containsKey(t.optString("course_id")) && t.optString("day_date").compareTo(today()) <= 0);
        if (!tasks.isEmpty()) {
            JSONObject task = sort(tasks, t -> t.optString("day_date") + t.optLong("created_at"), false).get(0);
            String type = J.str(task, "task_type");
            return J.obj("title", task.optString("title"), "course_id", task.optString("course_id"),
                    "studio", type.equals("material") ? "materials" : type.equals("practice") || type.equals("exam") ? "practice" : "hub",
                    "reason", "Ada di rencana belajarmu untuk hari ini.");
        }
        int due = dueCards(null);
        if (due > 0) return J.obj("title", "Ulangi " + due + " flashcard", "reason", "Tidak ada tenggat mendesak, dan kartu ini sudah waktunya diulang.", "studio", "review");
        for (JSONObject r : sort(Db.all("roadmap_items", r -> courses.containsKey(r.optString("course_id")) && !r.optString("status").equals("mastered")),
                r -> (r.optString("status").equals("learning") ? "0" : "1") + String.format(Locale.US, "%06d", r.optInt("sort_order")), false))
            return J.obj("title", r.optString("title"), "course_id", r.optString("course_id"), "studio", "agent",
                    "prompt", "Lanjutkan belajar topik \"" + r.optString("title") + "\". Jelaskan bertahap dan cek pemahaman saya.", "reason", "Topik berikutnya di silabusmu.");
        return null;
    }

    public static int streakDays() {
        Set<String> active = new HashSet<>();
        for (JSONObject m : Db.where("session_messages", "role", "user")) active.add(date(m.optLong("created_at")));
        for (JSONObject a : Db.all("quiz_attempts")) active.add(date(a.optLong("created_at")));
        for (JSONObject n : Db.all("notes")) active.add(date(n.optLong("updated_at")));
        for (JSONObject l : Db.all("study_time_logs")) active.add(date(l.optLong("created_at")));
        Calendar day = Calendar.getInstance();
        if (!active.contains(date(day.getTimeInMillis()))) day.add(Calendar.DATE, -1);
        int streak = 0;
        while (active.contains(date(day.getTimeInMillis()))) {
            streak++;
            day.add(Calendar.DATE, -1);
        }
        return streak;
    }

    private static String ics(String text) {
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n");
    }

    public static String calendar() {
        StringBuilder out = new StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Luminary Space//ID\r\n");
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.US);
        String stamp = new SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).format(new Date());
        for (JSONObject d : deadlines(null)) {
            JSONObject c = Db.get("courses", J.str(d, "course_id"));
            if (c == null || d.optInt("done") != 0) continue;
            String date = J.str(d, "due_date").replace("-", "");
            out.append("BEGIN:VEVENT\r\nUID:").append(J.str(d, "id")).append("\r\nDTSTAMP:").append(stamp).append("\r\nDTSTART;VALUE=DATE:").append(date)
                    .append("\r\nSUMMARY:").append(ics("[" + J.str(d, "kind").toUpperCase(Locale.ROOT) + "] " + J.str(d, "title") + " - " + J.str(c, "name"))).append("\r\nEND:VEVENT\r\n");
        }
        String[] by = {"MO", "TU", "WE", "TH", "FR", "SA", "SU"};
        for (JSONObject s : Db.all("course_schedules")) {
            JSONObject c = Db.get("courses", J.str(s, "course_id"));
            if (c == null) continue;
            Calendar first = Calendar.getInstance();
            int weekday = Math.max(1, Math.min(7, s.optInt("day_of_week")));
            first.add(Calendar.DATE, (weekday - ((first.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1) + 7) % 7);
            String date = day.format(first.getTime());
            out.append("BEGIN:VEVENT\r\nUID:").append(J.str(s, "id")).append("\r\nDTSTAMP:").append(stamp)
                    .append("\r\nDTSTART:").append(date).append('T').append(J.str(s, "start_time").replace(":", "")).append("00")
                    .append("\r\nDTEND:").append(date).append('T').append(J.str(s, "end_time").replace(":", "")).append("00")
                    .append("\r\nRRULE:FREQ=WEEKLY;BYDAY=").append(by[weekday - 1]).append(";COUNT=16\r\nSUMMARY:").append(ics("Kuliah: " + J.str(c, "name")));
            if (!J.str(s, "room").isEmpty()) out.append("\r\nLOCATION:").append(ics(J.str(s, "room")));
            out.append("\r\nEND:VEVENT\r\n");
        }
        return out.append("END:VCALENDAR\r\n").toString();
    }

    private static final String[][] BACKUP = {{"courses", "courses"}, {"roadmap_items", "roadmap"}, {"deadlines", "deadlines"}, {"notes", "notes"},
            {"flashcard_decks", "decks"}, {"flashcards", "flashcards"}, {"quiz_sets", "quizzes"}, {"quiz_attempts", "attempts"}, {"study_plan_tasks", "tasks"}};

    public static String backup() {
        JSONObject out = J.obj("version", 1, "exportedAt", today());
        for (String[] col : BACKUP) J.put(out, col[1], J.array(Db.all(col[0])));
        return out.toString();
    }

    public static int restore(String text) throws Exception {
        JSONObject body = J.parse(text);
        if (body.optJSONArray("courses") == null) throw new Exception("Format file backup tidak valid.");
        int courses = 0;
        for (String[] col : BACKUP)
            for (JSONObject row : J.list(body, col[1])) {
                if (J.str(row, "id").isEmpty() || Db.get(col[0], J.str(row, "id")) != null) continue;
                if (row.has("questions_json")) J.put(row, "questions", J.parseArray(row.optString("questions_json")));
                if (row.has("answers_json")) J.put(row, "answers", J.parse(row.optString("answers_json")));
                row.remove("questions_json");
                row.remove("answers_json");
                row.remove("user_id");
                Db.put(col[0], row);
                if (col[0].equals("courses")) courses++;
            }
        return courses;
    }

    public static void write(OutputStream out, String text) throws IOException {
        try (OutputStream target = out) {
            target.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
