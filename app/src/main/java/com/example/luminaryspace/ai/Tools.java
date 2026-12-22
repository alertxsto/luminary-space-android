package com.example.luminaryspace.ai;

import com.example.luminaryspace.data.Blobs;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Pdf;
import com.example.luminaryspace.study.Study;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.Arrays;
import java.util.List;

public final class Tools {
    private Tools() {
    }

    public static final class Result {
        public final String text;
        public final JSONObject details;
        public final boolean isError;

        Result(String text, JSONObject details, boolean isError) {
            this.text = text;
            this.details = details;
            this.isError = isError;
        }
    }

    private static Result out(Object data, Object... details) {
        return new Result(data.toString(), J.obj(details), false);
    }

    private static Result error(String message) {
        return new Result(message, J.obj("error", message), true);
    }

    private static Result shown(JSONObject widget, String text) {
        return new Result(text, J.obj("widget", widget), false);
    }

    private static List<String> pins(String sessionId) {
        return J.strings(J.arr(Db.get("study_sessions", sessionId), "pinned_material_ids"));
    }

    private static JSONObject material(String courseId, String id) {
        JSONObject m = Db.get("materials", id);
        return m != null && courseId.equals(J.str(m, "course_id")) ? m : null;
    }

    private static int[] range(JSONObject p) {
        int start = Math.max(1, p.optInt("start_page", 1));
        return new int[]{start, Math.max(start, Math.min(p.optInt("end_page", start + 2), start + 14))};
    }

    private static JSONArray pick(List<JSONObject> rows, String... keys) {
        JSONArray out = new JSONArray();
        for (JSONObject row : rows) {
            JSONObject slim = new JSONObject();
            for (String key : keys) J.put(slim, key, row.opt(key));
            out.put(slim);
        }
        return out;
    }

    public static Result run(String name, JSONObject p, String courseId, String sessionId) {
        try {
            return call(name, p, courseId, sessionId);
        } catch (Exception e) {
            return error(e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private static Result call(String name, JSONObject p, String courseId, String sessionId) throws Exception {
        String title = J.str(p, "title");
        switch (name) {
            case "list_materials": {
                List<String> pinned = pins(sessionId);
                List<JSONObject> materials = Study.materials(courseId);
                for (JSONObject m : materials) J.put(m, "pinned", pinned.contains(J.str(m, "id")));
                List<JSONObject> notes = Study.notes(courseId);
                for (JSONObject n : notes) {
                    String content = J.str(n, "content");
                    J.put(n, "preview", content.substring(0, Math.min(180, content.length())));
                }
                return out(J.obj("course", Db.get("courses", courseId),
                                "materials", pick(materials, "id", "title", "filename", "category", "page_count", "last_page", "index_status", "pinned"),
                                "roadmap", pick(Study.roadmap(courseId), "id", "title", "status", "material_id", "page_start", "page_end"),
                                "notes", pick(notes, "id", "title", "updated_at", "preview"),
                                "deadlines", pick(Study.deadlines(courseId), "id", "title", "kind", "due_date", "done")),
                        "summary", materials.size() + " materi");
            }
            case "inspect_pdf": {
                JSONObject m = material(courseId, J.str(p, "material_id"));
                if (m == null) return error("Materi tidak ditemukan di matkul ini");
                File file = Blobs.load(J.str(m, "id"));
                if (file == null) return error("File materi belum ada di perangkat ini.");
                JSONObject info = Study.isPdf(m) ? Pdf.inspect(file)
                        : J.obj("page_count", Study.readPages(file, false, 1, 1).optInt("page_count"), "toc", new JSONArray());
                Db.patch("materials", J.str(m, "id"), "page_count", info.optInt("page_count"), "toc", info.opt("toc"));
                J.put(info, "material_id", J.str(m, "id"));
                J.put(info, "title", J.str(m, "title"));
                return out(info, "title", J.str(m, "title"), "page_count", info.optInt("page_count"));
            }
            case "index_material": {
                JSONObject m = material(courseId, J.str(p, "material_id"));
                if (m == null) return error("Materi tidak ditemukan");
                int pages = Study.index(J.str(m, "id"));
                return out(J.obj("material_id", J.str(m, "id"), "indexed_pages", pages), "title", J.str(m, "title"), "indexed_pages", pages);
            }
            case "search_materials": {
                List<String> targets = J.strings(J.arr(p, "material_ids"));
                if (targets.isEmpty()) targets = pins(sessionId);
                int indexed = 0;
                if (!p.has("auto_index_pinned") || p.optBoolean("auto_index_pinned")) {
                    for (JSONObject m : Study.materials(courseId)) {
                        if (indexed >= 3 || J.str(m, "index_status").equals("indexed")) continue;
                        if (!targets.isEmpty() && !targets.contains(J.str(m, "id"))) continue;
                        try {
                            Study.index(J.str(m, "id"));
                            indexed++;
                        } catch (Exception skipped) {
                            indexed += 0;
                        }
                    }
                }
                String query = J.str(p, "query");
                List<JSONObject> hits = Study.searchPages(query, courseId, targets, Math.min(20, Math.max(1, p.optInt("limit", 8))));
                return out(J.obj("query", query, "hits", J.array(hits)), "query", query, "hit_count", hits.size());
            }
            case "read_pdf_pages": {
                JSONObject m = material(courseId, J.str(p, "material_id"));
                if (m == null) return error("Materi tidak ditemukan");
                File file = Blobs.load(J.str(m, "id"));
                if (file == null) return error("File materi belum ada di perangkat ini.");
                int[] r = range(p);
                JSONObject data = Study.readPages(file, Study.isPdf(m), r[0], r[1]);
                J.put(data, "material_id", J.str(m, "id"));
                J.put(data, "title", J.str(m, "title"));
                return out(data, "title", J.str(m, "title"), "start_page", data.optInt("start_page"), "end_page", data.optInt("end_page"));
            }
            case "present_quiz": {
                if (title.isEmpty()) title = "Latihan Kuis";
                JSONArray questions = J.arr(p, "questions");
                if (questions.length() == 0) return error("questions wajib diisi.");
                JSONObject quiz = Study.addQuiz(courseId, title, questions, "agent");
                return shown(J.obj("type", "quiz", "quizId", J.str(quiz, "id"), "title", title, "questions", questions),
                        "Kuis \"" + title + "\" (" + questions.length() + " soal) sudah tampil di chat dan tersimpan di Bank Soal. Beri pengantar singkat saja.");
            }
            case "present_flashcards": {
                if (title.isEmpty()) title = "Dek Flashcard";
                List<JSONObject> cards = J.list(p, "cards");
                if (cards.isEmpty()) return error("cards wajib diisi.");
                JSONObject deck = Study.addDeck(courseId, title, "agent");
                for (JSONObject c : cards)
                    Study.newCard(deck, J.str(c, "front"), J.str(c, "back"), J.str(c, "hint"), J.str(c, "material_id"), c.optInt("page"));
                return shown(J.obj("type", "flashcards", "deckId", J.str(deck, "id"), "title", title, "cards", J.arr(p, "cards")),
                        "Dek \"" + title + "\" (" + cards.size() + " kartu) sudah tampil dan tersimpan di Latihan.");
            }
            case "present_concept_map":
            case "present_step_guide":
            case "present_comparison":
            case "present_diagram":
            case "present_interactive_trace":
            case "present_formula_explorer":
            case "present_web_resources":
            case "ask_study_choices": {
                JSONObject widget = J.copy(p);
                String type = name.equals("ask_study_choices") ? "choices" : name.substring("present_".length());
                J.put(widget, "type", type);
                return shown(widget, "Kartu " + type + " sudah ditampilkan ke pengguna." + (type.equals("choices") ? " Tunggu pilihannya." : ""));
            }
            case "present_code_exercise": {
                if (!Arrays.asList("python", "javascript", "sql").contains(J.str(p, "lang"))) return error("lang harus python, javascript, atau sql.");
                if (J.str(p, "task").isEmpty()) return error("task wajib diisi.");
                return shown(J.obj("type", "code_exercise", "title", title, "lang", J.str(p, "lang"), "task", J.str(p, "task"),
                        "starterCode", J.str(p, "starter_code"), "tests", J.arr(p, "tests")), "Latihan \"" + title + "\" sudah ditampilkan.");
            }
            case "present_interactive_visual": {
                String html = J.str(p, "html");
                if (html.trim().isEmpty() || html.length() > 60_000) return error("html wajib diisi dan maksimal 60000 byte.");
                return shown(J.obj("type", "interactive_visual", "title", title, "html", html, "explanation", J.str(p, "explanation")), "Visual \"" + title + "\" sudah ditampilkan.");
            }
            case "manage_roadmap": {
                if (p.optBoolean("replace_existing")) Db.deleteWhere("roadmap_items", r -> courseId.equals(r.optString("course_id")));
                for (JSONObject item : J.list(p, "items")) Study.addTopic(courseId, item);
                List<JSONObject> items = Study.roadmap(courseId);
                return shown(J.obj("type", "roadmap_updated", "count", items.size(), "items", J.array(items.subList(0, Math.min(8, items.size())))),
                        "Roadmap diperbarui (" + items.size() + " topik).");
            }
            case "add_deadline": {
                String due = J.str(p, "due_date");
                if (!due.matches("\\d{4}-\\d{2}-\\d{2}")) return error("due_date harus berformat YYYY-MM-DD.");
                if (title.isEmpty()) title = "Agenda";
                Study.addDeadline(courseId, title, J.str(p, "kind"), due, J.str(p, "notes"));
                return out("Agenda \"" + title + "\" (" + due + ") ditambahkan.", "title", title);
            }
            case "save_study_note": {
                if (title.isEmpty()) title = "Catatan";
                JSONObject old = Db.get("notes", J.str(p, "note_id"));
                JSONObject note = old != null && courseId.equals(J.str(old, "course_id"))
                        ? Db.patch("notes", J.str(old, "id"), "title", title, "content", J.str(p, "content"), "updated_at", Study.now())
                        : Study.addNote(courseId, title, J.str(p, "content"), "agent");
                return shown(J.obj("type", "note_saved", "noteId", J.str(note, "id"), "title", title), "Catatan \"" + title + "\" tersimpan (id " + J.str(note, "id") + ").");
            }
            case "search_study_web": {
                String query = J.str(p, "query");
                if (query.isEmpty()) return error("query wajib diisi.");
                List<JSONObject> results = WebSearch.search(query, J.str(p, "mode", "pdf"), Math.min(12, Math.max(1, p.optInt("limit", 8))));
                return out(J.obj("query", query, "results", J.array(results)), "query", query, "count", results.size());
            }
            case "download_study_resource": {
                JSONObject m = Study.fromUrl(courseId, J.str(p, "url"), title, J.str(p, "category", "book"),
                        p.optBoolean("allow_webpage"), !p.has("auto_index") || p.optBoolean("auto_index"));
                return new Result(J.obj("material_id", J.str(m, "id"), "title", J.str(m, "title"), "page_count", m.optInt("page_count")).toString(),
                        J.obj("title", J.str(m, "title"), "widget", J.obj("type", "resource_downloaded", "materialId", J.str(m, "id"),
                                "title", J.str(m, "title"), "pageCount", m.optInt("page_count"), "sourceUrl", J.str(m, "source_url"))), false);
            }
            case "read_attachment_pages": {
                JSONObject a = Db.get("session_attachments", J.str(p, "attachment_id"));
                if (a == null || !courseId.equals(J.str(a, "course_id"))) return error("Lampiran tidak ditemukan di sesi ini");
                if (J.str(a, "kind").equals("image")) return error("Lampiran bertipe gambar, bukan PDF/teks.");
                File file = Blobs.load(J.str(a, "id"));
                if (file == null) return error("File lampiran tidak ada di perangkat ini.");
                int[] r = range(p);
                JSONObject data = Study.readPages(file, J.str(a, "kind").equals("pdf"), r[0], r[1]);
                J.put(data, "attachment_id", J.str(a, "id"));
                J.put(data, "filename", J.str(a, "filename"));
                return out(data, "title", J.str(a, "filename"));
            }
            case "propose_add_to_library": {
                JSONObject a = Db.get("session_attachments", J.str(p, "attachment_id"));
                if (a == null || !courseId.equals(J.str(a, "course_id"))) return error("Lampiran tidak ditemukan");
                JSONObject duplicate = null;
                for (JSONObject m : Study.materials(courseId))
                    if (J.str(m, "filename").equalsIgnoreCase(J.str(a, "filename")) || m.optLong("size_bytes") == a.optLong("size_bytes"))
                        duplicate = m;
                boolean already = duplicate != null || !J.str(a, "promoted_material_id").isEmpty();
                return shown(J.obj("type", "library_proposal", "attachmentId", J.str(a, "id"), "filename", J.str(a, "filename"),
                                "relevant", p.optBoolean("relevant") && !already, "isDuplicate", already,
                                "reason", J.str(p, "reason"), "suggestedTitle", J.str(p, "suggested_title", J.str(a, "filename")),
                                "suggestedCategory", J.str(p, "suggested_category", "slide")),
                        "Kartu penilaian untuk \"" + J.str(a, "filename") + "\" sudah ditampilkan" + (already ? " (sudah ada di Perpustakaan)." : "."));
            }
            default:
                return error("Tool tidak dikenal: " + name);
        }
    }
}
