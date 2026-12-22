package com.example.luminaryspace.ai;

import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import com.example.luminaryspace.App;
import com.example.luminaryspace.data.Blobs;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Agent {
    private Agent() {
    }

    private static final int MAX_TURNS = 24;

    public static final class Run {
        public final String sessionId, courseId;
        public volatile String status = "Menghubungkan...";
        public final StringBuffer content = new StringBuffer();
        public final StringBuffer thinking = new StringBuffer();
        public final JSONArray toolEvents = new JSONArray();
        public final JSONArray widgets = new JSONArray();
        public volatile boolean finished;
        public Runnable listener;
        private volatile okhttp3.Call call;
        private Llm.Ask ask;
        private String userMessageId;
        private final List<String> replaced = new ArrayList<>();
        private boolean pending;

        private Run(String sessionId, String courseId) {
            this.sessionId = sessionId;
            this.courseId = courseId;
        }

        private synchronized void changed() {
            if (pending) return;
            pending = true;
            main.postDelayed(() -> {
                synchronized (this) {
                    pending = false;
                }
                if (listener != null) listener.run();
            }, 120);
        }
    }

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService pool = Executors.newCachedThreadPool();
    private static final Map<String, Run> runs = new ConcurrentHashMap<>();

    public static Run active(String sessionId) {
        Run run = runs.get(sessionId);
        return run == null || run.finished ? null : run;
    }

    public static void stop(String sessionId) {
        Run run = active(sessionId);
        if (run == null) return;
        run.ask.stopped = true;
        if (run.call != null) run.call.cancel();
    }

    public static Run start(String sessionId, String message, List<String> attachmentIds, String replaceFrom) {
        if (active(sessionId) != null) return active(sessionId);
        JSONObject session = Db.get("study_sessions", sessionId);
        Run run = new Run(sessionId, J.str(session, "course_id"));
        List<JSONObject> prior = Study.messages(sessionId);
        List<String> ids = new ArrayList<>(attachmentIds);
        String text = message.trim();
        if (replaceFrom != null) {
            int at = 0;
            while (at < prior.size() && !J.str(prior.get(at), "id").equals(replaceFrom)) at++;
            while (at > 0 && (at >= prior.size() || !J.str(prior.get(at), "role").equals("user"))) at--;
            if (at < prior.size()) {
                if (text.isEmpty()) text = J.str(prior.get(at), "content");
                for (JSONObject a : J.list(prior.get(at), "attachments")) ids.add(J.str(a, "id"));
                for (JSONObject m : prior.subList(at, prior.size())) run.replaced.add(J.str(m, "id"));
                prior = prior.subList(0, at);
            }
        }
        List<JSONObject> attached = Db.all("session_attachments", a -> sessionId.equals(a.optString("session_id")) && ids.contains(a.optString("id")));
        if (text.isEmpty())
            text = attached.isEmpty() ? "" : "Tolong baca lampiran ini dan jelaskan secara bertahap.";

        run.userMessageId = Db.id("msg");
        JSONArray files = new JSONArray();
        for (JSONObject a : attached) files.put(J.obj("id", J.str(a, "id"), "filename", J.str(a, "filename"), "kind", J.str(a, "kind")));
        Db.put("session_messages", J.obj("id", run.userMessageId, "session_id", sessionId, "role", "user", "content", text,
                "attachments", files, "created_at", Study.now()));
        String title = J.str(session, "title");
        if (title.isEmpty() || title.equals("Sesi Baru")) {
            String words = text.replaceAll("(?m)^>.*$", "").replaceAll("\\s+", " ").trim();
            title = words.substring(0, Math.min(56, words.length()));
        }
        Db.patch("study_sessions", sessionId, "title", title, "updated_at", Study.now(), "failure", "");

        run.ask = new Llm.Ask();
        runs.put(sessionId, run);
        String sent = text;
        List<JSONObject> earlier = new ArrayList<>(prior.subList(Math.max(0, prior.size() - 20), prior.size()));
        pool.execute(() -> {
            String error = null;
            try {
                execute(run, session, earlier, sent, attached);
            } catch (Throwable e) {
                error = run.ask.stopped ? "Dihentikan oleh pengguna." : e.getMessage() == null ? e.toString() : e.getMessage();
            }
            finish(run, error);
        });
        return run;
    }

    private static final Map<String, String> MODES = new java.util.HashMap<>();

    static {
        MODES.put("tutor", "tutor (belajar mandiri, bertahap: intuisi, definisi formal, contoh konkret, cek pemahaman; mendalam, drill soal, atau ringkas sesuai permintaan)");
        MODES.put("kelas", "kelas (mahasiswa SEDANG di kelas: jawab sangat singkat. Baris pertama kalimat yang bisa langsung diucapkan ke dosen, lalu maksimal 3 poin dengan sitasi halaman bila ada, tutup dengan satu baris 'Mungkin ditanya lagi' dan satu baris 'Bisa ditanyakan balik'. Tanpa kuis atau widget kecuali diminta)");
        MODES.put("tugas", "tugas (membimbing mengerjakan tugas: JANGAN langsung beri jawaban akhir. Tanyakan apa yang sudah dicoba, beri satu petunjuk per balasan, tunjukkan letak salahnya. Jawaban penuh hanya jika diminta eksplisit setelah mencoba. Untuk soal pemrograman, pakai present_code_exercise; starter_code hanya kerangka)");
    }

    private static final List<String> GREETINGS = Arrays.asList("halo hallo helo hai hi hello hey hei p pagi siang sore malam selamat assalamualaikum tes test kak bang agent makasih terima kasih thanks thank you good morning".split(" "));

    private static boolean smallTalk(String message) {
        Matcher word = Pattern.compile("\\p{L}+").matcher(message.toLowerCase());
        int count = 0;
        while (word.find()) {
            if (!GREETINGS.contains(word.group())) return false;
            count++;
        }
        return count > 0;
    }

    private static List<String> weakSpots(String courseId) {
        List<String> spots = new ArrayList<>();
        for (JSONObject c : Study.of("flashcards", courseId)) {
            boolean weak = J.str(c, "last_rating").equals("again") || J.str(c, "last_rating").equals("hard") || J.dec(c, "ease_factor", 2.5) < 2.15;
            String front = J.str(c, "front");
            if (weak && spots.size() < 5) spots.add("Kartu: " + front.substring(0, Math.min(90, front.length())));
        }
        for (JSONObject attempt : Study.newestFirst(Study.of("quiz_attempts", courseId), "created_at")) {
            JSONObject quiz = Db.get("quiz_sets", J.str(attempt, "quiz_id"));
            List<JSONObject> questions = J.list(quiz, "questions");
            JSONObject answers = J.sub(attempt, "answers");
            for (int i = 0; i < questions.size() && spots.size() < 10; i++)
                if (answers.has(String.valueOf(i)) && answers.optInt(String.valueOf(i)) != questions.get(i).optInt("correctIndex", -1))
                    spots.add("Kuis \"" + J.str(quiz, "title") + "\": " + J.str(questions.get(i), "question"));
        }
        return spots;
    }

    private static String base64(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Blobs.copy(in, out);
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        }
    }

    private static List<Llm.Msg> history(List<JSONObject> rows, boolean flatten) {
        List<Llm.Msg> out = new ArrayList<>();
        int n = 0;
        for (JSONObject row : rows) {
            n++;
            String content = J.str(row, "content").trim();
            if (J.str(row, "role").equals("user")) {
                StringBuilder sent = new StringBuilder();
                for (JSONObject a : J.list(row, "attachments"))
                    sent.append("[Lampiran: ").append(J.str(a, "filename")).append(", attachment_id=").append(J.str(a, "id")).append("]\n");
                if (!content.isEmpty() || sent.length() > 0) out.add(new Llm.Msg("user", sent + content));
                continue;
            }
            List<JSONObject> events = J.list(row, "tool_events");
            if (!events.isEmpty() && !flatten) {
                Llm.Msg asked = new Llm.Msg("assistant", "");
                for (int i = 0; i < events.size(); i++)
                    asked.calls.add(new Llm.ToolCall("call_" + n + "_" + i, J.str(events.get(i), "name"), J.sub(events.get(i), "args").toString()));
                out.add(asked);
                for (int i = 0; i < events.size(); i++)
                    out.add(Llm.Msg.tool(asked.calls.get(i), J.str(events.get(i), "result")));
            }
            for (JSONObject e : flatten ? events : new ArrayList<JSONObject>())
                out.add(new Llm.Msg("user", "[Hasil " + J.str(e, "name") + " sebelumnya]\n" + J.str(e, "result")));
            if (!content.isEmpty()) out.add(new Llm.Msg("assistant", content));
        }
        return out;
    }

    private static void execute(Run run, JSONObject session, List<JSONObject> prior, String message, List<JSONObject> attached) throws Exception {
        String[] chosen = Providers.resolve(J.str(session, "model_provider"), J.str(session, "model_id"));
        Llm.Ask ask = run.ask;
        ask.provider = Db.get("ai_providers", chosen[0]);
        ask.model = chosen[1];
        ask.mode = Providers.thinkingMode(ask.provider, ask.model);
        ask.thinking = J.str(session, "thinking_level", "low");
        ask.sessionId = run.sessionId;
        ask.system = App.get().asset("agent_prompt.txt");
        ask.onCall = call -> run.call = call;
        ask.onText = delta -> {
            run.status = "Menulis jawaban...";
            run.content.append(delta);
            run.changed();
        };
        ask.onThinking = delta -> {
            run.status = "Berpikir...";
            run.thinking.append(delta);
            run.changed();
        };

        List<String> notes = new ArrayList<>();
        List<String[]> files = new ArrayList<>();
        StringBuilder documents = new StringBuilder();
        for (JSONObject a : attached) {
            boolean image = J.str(a, "kind").equals("image");
            if (!image)
                documents.append("- ").append(J.str(a, "filename")).append(" [attachment_id=").append(J.str(a, "id"))
                        .append(", hal=").append(a.optInt("page_count")).append("]\n  Cuplikan awal: ").append(J.str(a, "preview_text")).append('\n');
            if (!image && !J.str(a, "kind").equals("pdf")) continue;
            if (image ? !Providers.seesImages(ask.model) : !Providers.readsPdf(ask.model)) {
                notes.add(image ? "[Model ini tidak menerima gambar. Katakan itu ke pengguna.]" : "[Model ini tidak menerima PDF langsung. Baca isinya lewat tool.]");
                continue;
            }
            File file = Blobs.load(J.str(a, "id"));
            if (file != null) files.add(new String[]{J.str(a, "mime_type"), base64(file)});
        }

        JSONObject course = Db.get("courses", run.courseId);
        StringBuilder context = new StringBuilder("[Konteks Sesi] Matkul: ").append(J.str(course, "name"));
        if (!J.str(course, "code").isEmpty()) context.append(" (").append(J.str(course, "code")).append(')');
        String mode = MODES.get(J.str(session, "study_mode"));
        context.append("\n[Mode Belajar] ").append(mode == null ? MODES.get("tutor") : mode);
        context.append("\n[Hari Ini] ").append(Study.today());
        if (!J.str(course, "syllabus").isEmpty()) context.append("\n[Silabus Tersimpan] Ya, baca lewat list_materials");
        List<String> spots = weakSpots(run.courseId);
        if (!spots.isEmpty()) context.append("\n[Area Lemah Mahasiswa]\n- ").append(String.join("\n- ", spots));
        StringBuilder pinned = new StringBuilder();
        for (String id : J.strings(J.arr(session, "pinned_material_ids"))) {
            JSONObject m = Db.get("materials", id);
            if (m != null) pinned.append(J.str(m, "title")).append(" [id=").append(id).append("]; ");
        }
        context.append('\n').append(pinned.length() > 0 ? "Materi di-pin sesi ini: " + pinned : "Belum ada materi di-pin (gunakan list_materials).");
        if (documents.length() > 0)
            context.append("\n[Lampiran Dokumen Sementara di Chat (belum masuk Perpustakaan)]\n").append(documents)
                    .append("Gunakan read_attachment_pages untuk membaca, lalu nilai kelayakannya dengan propose_add_to_library.");
        for (String note : notes) context.append('\n').append(note);

        ask.messages = history(prior, J.str(ask.provider, "kind").equals("gemini"));
        Llm.Msg current = new Llm.Msg("user", context + "\n\n---\n" + message);
        current.files.addAll(files);
        ask.messages.add(current);
        ask.tools = attached.isEmpty() && smallTalk(message) ? new JSONArray() : J.parseArray(App.get().asset("agent_tools.json"));

        for (int turn = 0; turn < MAX_TURNS; turn++) {
            if (ask.stopped) throw new IOException("Dihentikan");
            if (turn == MAX_TURNS - 1) {
                ask.tools = new JSONArray();
                ask.messages.add(new Llm.Msg("user", "Batas langkah tercapai. Jangan memanggil tool lagi; rangkum yang sudah dan belum dikerjakan."));
            }
            Llm.Turn result = Llm.run(ask);
            if (result.calls.isEmpty() || ask.tools.length() == 0) return;
            Llm.Msg asked = new Llm.Msg("assistant", result.text.toString());
            asked.calls = result.calls;
            asked.thinking = result.thinking;
            ask.messages.add(asked);
            if (run.content.length() > 0) run.content.append("\n\n");
            for (Llm.ToolCall call : result.calls) {
                if (ask.stopped) throw new IOException("Dihentikan");
                ask.messages.add(Llm.Msg.tool(call, tool(run, call)));
            }
        }
    }

    private static String tool(Run run, Llm.ToolCall call) {
        JSONObject args = J.parse(call.args.toString());
        JSONObject event = J.obj("name", call.name, "args", args, "status", "running");
        synchronized (run.toolEvents) {
            run.toolEvents.put(event);
        }
        run.status = label(call.name) + "...";
        run.changed();
        Tools.Result result = Tools.run(call.name, args, run.courseId, run.sessionId);
        J.put(event, "status", result.isError ? "error" : "done");
        J.put(event, "title", J.str(result.details, "title"));
        J.put(event, "result", result.text.substring(0, Math.min(8000, result.text.length())));
        JSONObject widget = result.details.optJSONObject("widget");
        if (widget != null) run.widgets.put(widget);
        run.changed();
        return result.text;
    }

    public static String label(String tool) {
        switch (tool) {
            case "list_materials":
                return "Melihat daftar materi";
            case "inspect_pdf":
                return "Membuka daftar isi";
            case "index_material":
                return "Mengindeks materi";
            case "search_materials":
                return "Mencari di materi";
            case "read_pdf_pages":
            case "read_attachment_pages":
                return "Membaca halaman";
            case "search_study_web":
                return "Mencari di web";
            case "download_study_resource":
                return "Mengunduh referensi";
            case "save_study_note":
                return "Menyimpan catatan";
            case "manage_roadmap":
                return "Menyusun roadmap";
            case "add_deadline":
                return "Menambah deadline";
            default:
                return "Menyiapkan kartu";
        }
    }

    private static void finish(Run run, String error) {
        run.finished = true;
        runs.remove(run.sessionId);
        if (Db.get("study_sessions", run.sessionId) != null) {
            boolean answered = run.content.length() > 0 || run.toolEvents.length() > 0;
            String problem = error != null ? error : answered ? null : "Model tidak memberi jawaban.";
            if (!run.replaced.isEmpty() && problem != null) {
                Db.delete("session_messages", run.userMessageId);
            } else {
                for (String id : run.replaced) Db.delete("session_messages", id);
                if (answered)
                    Db.put("session_messages", J.obj("id", Db.id("msg"), "session_id", run.sessionId, "role", "assistant",
                            "content", run.content.toString().trim(), "thinking", run.thinking.toString(), "tool_events", run.toolEvents,
                            "widgets", run.widgets, "created_at", Study.now()));
            }
            Db.patch("study_sessions", run.sessionId, "failure", problem == null ? "" : problem, "updated_at", Study.now());
        }
        main.post(() -> {
            if (run.listener != null) run.listener.run();
        });
    }
}
