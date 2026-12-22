package com.example.luminaryspace.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.example.luminaryspace.ai.Agent;
import com.example.luminaryspace.data.Blobs;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Pdf;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class ChatPane extends Screen {
    private final CourseScreen host;
    private String sessionId;
    private LinearLayout header, list, attachRow;
    private ScrollView scroll;
    private EditText input;
    private android.widget.ImageButton send;
    private final List<String> pending = new ArrayList<>();
    private String pendingPrompt, pendingPin;
    private Agent.Run run;
    private TextView liveStatus, liveThinking;
    private View liveText;
    private LinearLayout liveTools, liveWidgets;
    private int shownWidgets;

    ChatPane(CourseScreen host) {
        this.host = host;
    }

    String courseId() {
        return host.courseId;
    }

    public void prefill(String prompt, String pinMaterialId) {
        pendingPrompt = prompt;
        pendingPin = pinMaterialId;
        if (input != null && sessionId != null) applyPending();
    }

    private void applyPending() {
        if (pendingPin != null) {
            List<String> pins = J.strings(J.arr(session(), "pinned_material_ids"));
            if (!pins.contains(pendingPin)) pins.add(pendingPin);
            Db.patch("study_sessions", sessionId, "pinned_material_ids", J.array(pins));
            drawHeader();
        }
        if (pendingPrompt != null) input.setText(pendingPrompt);
        pendingPrompt = null;
        pendingPin = null;
    }

    private JSONObject session() {
        return Db.get("study_sessions", sessionId);
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        header = Ui.row();
        Ui.pad(header, 12, 0, 12, 0);
        page.addView(Ui.hscroll(header));
        scroll = new ScrollView(act);
        list = Ui.col();
        Ui.pad(list, 12, 4, 12, 12);
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        attachRow = Ui.row();
        Ui.pad(attachRow, 12, 0, 12, 0);
        page.addView(Ui.hscroll(attachRow));
        LinearLayout bar = Ui.row();
        bar.setGravity(Gravity.BOTTOM);
        Ui.pad(bar, 12, 6, 12, 10);
        LinearLayout pill = Ui.row();
        pill.setGravity(Gravity.BOTTOM);
        pill.setBackground(Ui.box(Ui.recessed, 0, 28));
        Ui.pad(pill, 4, 2, 4, 2);
        android.widget.ImageButton attach = Ui.iconButton(com.example.luminaryspace.R.drawable.ic_attach, v -> Ui.menu(new String[]{"Foto atau gambar", "PDF, Markdown, atau teks"}, which ->
                act.pick(which == 0 ? new String[]{"image/*"} : new String[]{"application/pdf", "text/markdown", "text/plain"}, this::ingest)));
        pill.addView(attach, Ui.lp(Ui.dp(44), Ui.dp(48)));
        input = new EditText(act);
        input.setHint("Tanya Study Agent");
        input.setHintTextColor(Ui.muted);
        input.setTextColor(Ui.ink);
        input.setTextSize(15.5f);
        input.setBackground(null);
        input.setMaxLines(5);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        Ui.pad(input, 4, 12, 8, 12);
        pill.addView(input, Ui.weight(1));
        bar.addView(pill, Ui.weight(1));
        send = new android.widget.ImageButton(act);
        send.setImageResource(com.example.luminaryspace.R.drawable.ic_send);
        send.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.hiOn));
        send.setBackground(Ui.box(Ui.hi, 0, 24));
        send.setOnClickListener(v -> {
            if (Agent.active(sessionId) != null) Agent.stop(sessionId);
            else send(input.getText().toString());
        });
        bar.addView(send, Ui.margin(Ui.lp(Ui.dp(48), Ui.dp(48)), 8, 0, 0, 0));
        page.addView(bar);
        return page;
    }

    @Override
    protected void onShow() {
        List<JSONObject> sessions = Study.sessions(host.courseId);
        if (sessionId == null || Db.get("study_sessions", sessionId) == null)
            sessionId = sessions.isEmpty() ? J.str(Study.newSession(host.courseId), "id") : J.str(sessions.get(0), "id");
        Md.onCite = link -> {
            String[] parts = link.split("/");
            if (Db.get("materials", parts[0]) == null) Ui.toast("Materi rujukan sudah tidak ada.");
            else act.push(new ReaderScreen(parts[0], parts.length > 1 ? Integer.parseInt(parts[1]) : 1));
        };
        drawHeader();
        run = Agent.active(sessionId);
        if (run != null) run.listener = this::changed;
        drawAll();
        if (pendingPrompt != null || pendingPin != null) applyPending();
    }

    @Override
    protected void onHide() {
        if (run != null) run.listener = null;
        if (input != null && sessionId != null) {
            ((android.view.inputmethod.InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
    }

    private void drawHeader() {
        header.removeAllViews();
        JSONObject s = session();
        String title = J.str(s, "title");
        header.addView(chip(title.length() > 22 ? title.substring(0, 22) + "…" : title, v -> sessionMenu()));
        String mode = J.str(s, "study_mode", "tutor");
        header.addView(chip(mode.substring(0, 1).toUpperCase() + mode.substring(1), v -> Ui.menu(new String[]{"Tutor (bertahap)", "Kelas (jawaban singkat)", "Tugas (dibimbing)"}, which -> {
            Db.patch("study_sessions", sessionId, "study_mode", new String[]{"tutor", "kelas", "tugas"}[which]);
            drawHeader();
        })));
        JSONObject prefs = Study.preferences();
        String model = J.str(s, "model_id").isEmpty() ? J.str(prefs, "default_model_id") : J.str(s, "model_id");
        header.addView(chip(model.isEmpty() ? "Pilih model" : model, v -> Pickers.model((p, m) -> {
            Db.patch("study_sessions", sessionId, "model_provider", p, "model_id", m);
            drawHeader();
        })));
        header.addView(chip("Berpikir: " + Pickers.levelName(J.str(s, "thinking_level", "low")), v -> Pickers.thinking(level -> {
            Db.patch("study_sessions", sessionId, "thinking_level", level);
            drawHeader();
        })));
        int pins = J.arr(s, "pinned_material_ids").length();
        header.addView(chip(pins == 0 ? "Sematkan materi" : pins + " materi disematkan", v -> pinDialog()));
    }

    private TextView chip(String label, View.OnClickListener click) {
        TextView t = Ui.assist(label, click);
        t.setLayoutParams(Ui.margin(Ui.lp(-2, -2), 0, 0, 8, 0));
        return t;
    }

    private void pinDialog() {
        List<JSONObject> materials = Study.materials(host.courseId);
        if (materials.isEmpty()) {
            Ui.toast("Belum ada materi di mata kuliah ini.");
            return;
        }
        List<String> pins = J.strings(J.arr(session(), "pinned_material_ids"));
        String[] names = new String[materials.size()];
        boolean[] on = new boolean[names.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = J.str(materials.get(i), "title");
            on[i] = pins.contains(J.str(materials.get(i), "id"));
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(act).setTitle("Materi yang dipakai agent")
                .setMultiChoiceItems(names, on, (d, which, checked) -> on[which] = checked)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Simpan", (d, w) -> {
                    List<String> ids = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) ids.add(J.str(materials.get(i), "id"));
                    Db.patch("study_sessions", sessionId, "pinned_material_ids", J.array(ids));
                    drawHeader();
                }).show();
    }

    private void sessionMenu() {
        Ui.menu(new String[]{"Sesi baru", "Ganti sesi", "Ubah nama", "Simpan transkrip jadi catatan", "Hapus sesi"}, which -> {
            if (which == 0) {
                if (Agent.active(sessionId) != null) {
                    Ui.toast("Tunggu jawaban selesai dulu.");
                    return;
                }
                switchTo(J.str(Study.newSession(host.courseId), "id"));
            } else if (which == 1) {
                List<JSONObject> sessions = Study.sessions(host.courseId);
                String[] names = new String[sessions.size()];
                for (int i = 0; i < names.length; i++) names[i] = J.str(sessions.get(i), "title");
                Ui.menu(names, w -> switchTo(J.str(sessions.get(w), "id")));
            } else if (which == 2) {
                Ui.ask("Nama sesi", "Nama", J.str(session(), "title"), t -> {
                    if (!t.isEmpty()) Db.patch("study_sessions", sessionId, "title", t);
                    drawHeader();
                });
            } else if (which == 3) {
                StringBuilder md = new StringBuilder();
                for (JSONObject m : Study.messages(sessionId))
                    md.append("### ").append(J.str(m, "role").equals("user") ? "Saya" : "Study Agent").append("\n\n").append(J.str(m, "content")).append("\n\n---\n\n");
                JSONObject note = Study.addNote(host.courseId, "Transkrip: " + J.str(session(), "title"), md.toString(), "user");
                Ui.toast("Tersimpan sebagai catatan.");
            } else {
                Ui.confirm("Hapus sesi ini?", () -> {
                    if (Agent.active(sessionId) != null) Agent.stop(sessionId);
                    Study.deleteSession(sessionId);
                    List<JSONObject> rest = Study.sessions(host.courseId);
                    switchTo(rest.isEmpty() ? J.str(Study.newSession(host.courseId), "id") : J.str(rest.get(0), "id"));
                });
            }
        });
    }

    private void switchTo(String id) {
        if (run != null) run.listener = null;
        sessionId = id;
        pending.clear();
        drawAttachments();
        drawHeader();
        run = Agent.active(sessionId);
        if (run != null) run.listener = this::changed;
        drawAll();
    }

    private String expand(String text) {
        String t = text.trim();
        String[][] commands = {
                {"/kuis", "Buatkan kuis pilihan ganda 5 soal", "present_quiz"},
                {"/flashcards", "Buatkan 8 flashcard", "present_flashcards"},
                {"/langkah", "Jelaskan langkah demi langkah", "present_step_guide"},
                {"/bandingkan", "Bandingkan", "present_comparison"}};
        for (String[] c : commands)
            if (t.equals(c[0]) || t.startsWith(c[0] + " ")) {
                String rest = t.substring(c[0].length()).trim();
                return c[1] + (rest.isEmpty() ? " dari materi yang sedang dipelajari" : (c[0].equals("/bandingkan") ? " " : " tentang ") + rest) + ". Tampilkan dengan " + c[2] + ".";
            }
        return t;
    }

    void send(String text) {
        sendReplacing(text, null);
    }

    private void sendReplacing(String text, String replaceFrom) {
        if (Agent.active(sessionId) != null) return;
        String message = expand(text);
        if (message.isEmpty() && pending.isEmpty() && replaceFrom == null) return;
        input.setText("");
        run = Agent.start(sessionId, message, new ArrayList<>(pending), replaceFrom);
        pending.clear();
        drawAttachments();
        run.listener = this::changed;
        drawHeader();
        drawAll();
    }

    private void changed() {
        if (run == null) return;
        if (run.finished) {
            run.listener = null;
            run = null;
            drawHeader();
            drawAll();
        } else drawLive();
    }

    private boolean nearBottom() {
        View child = scroll.getChildAt(0);
        return child == null || child.getBottom() - (scroll.getHeight() + scroll.getScrollY()) < Ui.dp(220);
    }

    private void toBottom() {
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void drawAll() {
        list.removeAllViews();
        liveText = null;
        List<JSONObject> messages = Study.messages(sessionId);
        if (messages.isEmpty() && run == null) {
            LinearLayout empty = Ui.col();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            Ui.pad(empty, 8, 40, 8, 0);
            empty.addView(Ui.leading(com.example.luminaryspace.R.drawable.ic_ai), Ui.margin(Ui.lp(Ui.dp(40), Ui.dp(40)), 0, 0, 0, 12));
            TextView hello = Ui.text("Tanya apa saja soal mata kuliah ini", 18, Ui.ink);
            hello.setGravity(Gravity.CENTER);
            empty.addView(hello);
            TextView sub = Ui.body("Study Agent bisa membaca materimu, mencari referensi, dan membuat kuis, flashcard, atau diagram.");
            sub.setGravity(Gravity.CENTER);
            empty.addView(sub);
            empty.addView(Ui.space(16));
            String[][] ideas = {{"Ringkas materi", "Ringkas materi yang sudah ada dan tunjukkan poin pentingnya."}, {"Buat kuis", "/kuis"}, {"Buat flashcard", "/flashcards"}, {"Susun langkah belajar", "/langkah"}};
            for (String[] idea : ideas)
                empty.addView(Ui.assist(idea[0], v -> {
                    input.setText(idea[1]);
                    input.setSelection(input.getText().length());
                    input.requestFocus();
                }), Ui.margin(Ui.lp(-2, -2), 0, 0, 0, 4));
            list.addView(empty, Ui.fill());
        }
        for (JSONObject m : messages) list.addView(bubble(m), Ui.margin(Ui.fill(), 0, 0, 0, 12));
        if (run != null) {
            LinearLayout live = Ui.col();
            liveStatus = Ui.small("");
            liveThinking = Ui.small("");
            liveThinking.setMaxLines(3);
            liveTools = Ui.col();
            liveWidgets = Ui.col();
            liveText = Md.view("", 15);
            live.addView(liveTools);
            live.addView(liveThinking);
            live.addView(liveText);
            live.addView(liveWidgets);
            live.addView(liveStatus);
            list.addView(live, Ui.fill());
            shownWidgets = 0;
            send.setImageResource(com.example.luminaryspace.R.drawable.ic_stop);
            drawLive();
        } else {
            send.setImageResource(com.example.luminaryspace.R.drawable.ic_send);
            String failure = J.str(session(), "failure");
            if (!failure.isEmpty()) {
                LinearLayout box = Ui.card();
                box.setBackground(Ui.box(Ui.tint(Ui.danger, 28), Ui.danger, 14));
                box.addView(Ui.text(failure, 14, Ui.ink));
                if (!messages.isEmpty() && J.str(messages.get(messages.size() - 1), "role").equals("user")) {
                    box.addView(Ui.space(8));
                    box.addView(Ui.ghost("Coba lagi", v -> sendReplacing("", J.str(messages.get(messages.size() - 1), "id"))), Ui.fill());
                }
                list.addView(box, Ui.fill());
            }
        }
        toBottom();
    }

    private void drawLive() {
        if (run == null || liveText == null) return;
        boolean follow = nearBottom();
        liveStatus.setText(run.status);
        String thinking = run.thinking.toString();
        liveThinking.setVisibility(run.content.length() == 0 && !thinking.isEmpty() ? View.VISIBLE : View.GONE);
        liveThinking.setText(thinking.substring(Math.max(0, thinking.length() - 240)));
        Md.set((TextView) liveText, run.content.toString());
        synchronized (run.toolEvents) {
            liveTools.removeAllViews();
            for (JSONObject e : J.list(run.toolEvents)) liveTools.addView(toolLine(e));
        }
        for (; shownWidgets < run.widgets.length(); shownWidgets++)
            liveWidgets.addView(Widgets.build(act, this, run.widgets.optJSONObject(shownWidgets)), Ui.margin(Ui.fill(), 0, 8, 0, 0));
        if (follow) toBottom();
    }

    private View toolLine(JSONObject e) {
        String status = J.str(e, "status");
        String mark = status.equals("done") ? "✓ " : status.equals("error") ? "✗ " : "… ";
        String detail = J.str(e, "title");
        return Ui.text(mark + Agent.label(J.str(e, "name")) + (detail.isEmpty() ? "" : ": " + detail), 12.5f, status.equals("error") ? Ui.danger : Ui.muted);
    }

    private View bubble(JSONObject m) {
        String content = J.str(m, "content");
        if (J.str(m, "role").equals("user")) {
            LinearLayout wrap = Ui.col();
            wrap.setGravity(Gravity.END);
            LinearLayout b = Ui.col();
            Ui.pad(b, 14, 10, 14, 10);
            b.setBackground(Ui.box(Ui.pc, 0, 20));
            for (JSONObject a : J.list(m, "attachments")) b.addView(Ui.text("Lampiran: " + J.str(a, "filename"), 12.5f, Ui.onPc));
            if (!content.isEmpty()) b.addView(Ui.text(content, 15, Ui.onPc));
            b.setOnLongClickListener(v -> {
                Ui.menu(new String[]{"Edit & kirim ulang", "Salin"}, which -> {
                    if (which == 1) copy(content);
                    else {
                        EditText edit = Ui.area("Pesan", content, 3);
                        Ui.form("Edit pesan", edit, "Kirim", () -> sendReplacing(edit.getText().toString(), J.str(m, "id")));
                    }
                });
                return true;
            });
            wrap.addView(b, new LinearLayout.LayoutParams(-2, -2));
            return wrap;
        }
        LinearLayout box = Ui.col();
        for (JSONObject e : J.list(m, "tool_events")) box.addView(toolLine(e));
        String thinking = J.str(m, "thinking");
        if (!thinking.isEmpty()) {
            TextView t = Ui.small("Proses berpikir ▸");
            TextView body = Ui.small(thinking);
            body.setVisibility(View.GONE);
            t.setOnClickListener(v -> {
                body.setVisibility(body.getVisibility() == View.GONE ? View.VISIBLE : View.GONE);
                t.setText(body.getVisibility() == View.GONE ? "Proses berpikir ▸" : "Proses berpikir ▾");
            });
            box.addView(t);
            box.addView(body);
        }
        if (!content.isEmpty()) box.addView(Md.view(content, 15));
        for (JSONObject w : J.list(m, "widgets")) box.addView(Widgets.build(act, this, w), Ui.margin(Ui.fill(), 0, 8, 0, 0));
        LinearLayout actions = Ui.row();
        actions.addView(small("Salin", v -> copy(content)));
        actions.addView(small("Jadikan catatan", v -> {
            String first = content.trim().split("\n")[0].replaceAll("^[#*>\\-\\s]+", "").replaceAll("[*`]", "");
            Study.addNote(host.courseId, first.substring(0, Math.min(72, first.length())).isEmpty() ? "Catatan Study Agent" : first.substring(0, Math.min(72, first.length())), content, "agent");
            Ui.toast("Tersimpan di Catatan.");
        }));
        actions.addView(small("Ulangi", v -> sendReplacing("", J.str(m, "id"))));
        box.addView(Ui.space(4));
        box.addView(actions);
        return box;
    }

    private TextView small(String label, View.OnClickListener click) {
        TextView t = Ui.flat(label, click);
        t.setTextSize(12.5f);
        ((com.google.android.material.button.MaterialButton) t).setInsetTop(0);
        ((com.google.android.material.button.MaterialButton) t).setInsetBottom(0);
        t.setMinHeight(Ui.dp(36));
        t.setMinimumHeight(Ui.dp(36));
        Ui.pad(t, 8, 0, 8, 0);
        return t;
    }

    private void copy(String text) {
        ((ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("pesan", text));
        Ui.toast("Disalin.");
    }

    private void drawAttachments() {
        attachRow.removeAllViews();
        for (String id : pending) {
            JSONObject a = Db.get("session_attachments", id);
            if (a == null) continue;
            TextView chip = Ui.assist(J.str(a, "filename") + "  ×", v -> {
                pending.remove(id);
                Db.delete("session_attachments", id);
                Blobs.delete(id);
                drawAttachments();
            });
            attachRow.addView(chip, Ui.margin(Ui.lp(-2, -2), 0, 0, 6, 4));
        }
    }

    private void ingest(List<Uri> uris) {
        for (Uri uri : uris)
            Bg.run(() -> {
                String name = "lampiran", mime = act.getContentResolver().getType(uri);
                try (Cursor c = act.getContentResolver().query(uri, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        int col = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (col >= 0) name = c.getString(col);
                    }
                }
                if (mime == null) mime = name.toLowerCase().endsWith(".pdf") ? "application/pdf" : "text/plain";
                String kind = mime.startsWith("image/") ? "image" : mime.equals("application/pdf") ? "pdf" : "text";
                String id = Db.id("att");
                File file;
                try (InputStream in = act.getContentResolver().openInputStream(uri)) {
                    file = Blobs.save(id, in);
                }
                long limit = kind.equals("image") ? 12L << 20 : 40L << 20;
                if (file.length() > limit) {
                    Blobs.delete(id);
                    throw new Exception(name + " terlalu besar (maksimal " + (limit >> 20) + " MB).");
                }
                int pages = 0;
                String preview = "";
                if (kind.equals("pdf")) {
                    JSONObject info = Pdf.inspect(file);
                    pages = info.optInt("page_count");
                    preview = J.str(info, "preview");
                } else if (kind.equals("text")) preview = Study.read(file);
                return Db.put("session_attachments", J.obj("id", id, "session_id", sessionId, "course_id", host.courseId, "kind", kind,
                        "filename", name, "mime_type", mime, "size_bytes", file.length(), "page_count", pages,
                        "preview_text", preview.substring(0, Math.min(450, preview.length())), "created_at", Study.now()));
            }, row -> {
                pending.add(J.str(row, "id"));
                drawAttachments();
            });
    }
}
