package com.example.luminaryspace.ui;

import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NoteScreen extends Screen {
    private String noteId;
    private final String courseId;
    private boolean preview;
    private String title = "", content = "";
    private EditText titleField, contentField;
    private LinearLayout body;
    private static final Pattern WIKI = Pattern.compile("\\[\\[(.+?)\\]\\]");

    public NoteScreen(String noteId) {
        this(noteId, null);
    }

    public NoteScreen(String noteId, String courseId) {
        this.noteId = noteId;
        JSONObject n = noteId == null ? null : Db.get("notes", noteId);
        this.courseId = courseId != null ? courseId : J.str(n, "course_id");
        if (n != null) {
            title = J.str(n, "title");
            content = J.str(n, "content");
        }
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar(noteId == null ? "Catatan baru" : "Catatan", () -> act.pop(),
                Ui.iconButton(preview ? "✎" : "◉", v -> {
                    keep();
                    preview = !preview;
                    rebuild();
                }),
                Ui.iconButton("⋯", v -> Ui.menu(new String[]{"Sematkan / lepas", "Riwayat versi", "Hapus"}, which -> {
                    keep();
                    if (which == 0) {
                        if (save() != null) Db.patch("notes", noteId, "pinned", Db.get("notes", noteId).optInt("pinned") == 0 ? 1 : 0);
                        Ui.toast("Diperbarui.");
                    } else if (which == 1) {
                        save();
                        history();
                    } else if (noteId != null) {
                        Ui.confirm("Hapus catatan ini?", () -> {
                            Db.delete("notes", noteId);
                            noteId = null;
                            act.pop();
                        });
                    } else act.pop();
                }))));
        body = Ui.col();
        Ui.pad(body, 20, 4, 20, 24);
        if (preview) {
            TextView head = Ui.text(title.isEmpty() ? "Tanpa judul" : title, 26, Ui.ink);
            body.addView(head);
            body.addView(Ui.space(10));
            body.addView(Md.view(WIKI.matcher(content).replaceAll("**$1**"), 16));
            links();
        } else {
            titleField = plain("Judul", title, 24, false);
            titleField.setTypeface(Typeface.DEFAULT_BOLD);
            contentField = plain("Tulis dengan Markdown. Rumus pakai $...$, tautan catatan pakai [[Judul]].", content, 16, true);
            body.addView(titleField, Ui.fill());
            body.addView(Ui.space(6));
            body.addView(contentField, Ui.fill());
        }
        if (!preview) {
            LinearLayout tools = Ui.row();
            String[][] keys = {{"B", "**", "**"}, {"I", "*", "*"}, {"H", "## ", ""}, {"•", "- ", ""}, {"☐", "- [ ] ", ""}, {"∑", "$", "$"}, {"[[ ]]", "[[", "]]"}, {"</>", "`", "`"}};
            for (String[] k : keys) tools.addView(Ui.assist(k[0], v -> wrap(k[1], k[2])), Ui.margin(Ui.lp(-2, -2), 0, 0, 8, 0));
            LinearLayout bar = Ui.col();
            bar.setBackgroundColor(Ui.rail);
            Ui.pad(bar, 12, 8, 12, 8);
            bar.addView(Ui.hscroll(tools));
            page.addView(Ui.scroll(body), new LinearLayout.LayoutParams(-1, 0, 1));
            page.addView(bar, new LinearLayout.LayoutParams(-1, -2));
            return page;
        }
        page.addView(Ui.scroll(body), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    private EditText plain(String hint, String value, float size, boolean multi) {
        EditText e = new EditText(act);
        e.setBackground(null);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(size);
        e.setTextColor(Ui.ink);
        e.setHintTextColor(Ui.muted);
        e.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | (multi ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        if (multi) {
            e.setGravity(Gravity.TOP);
            e.setMinHeight(Ui.dp(320));
            e.setLineSpacing(0, 1.25f);
        }
        return e;
    }

    private void wrap(String before, String after) {
        if (contentField == null) return;
        int a = Math.max(0, contentField.getSelectionStart()), b = Math.max(0, contentField.getSelectionEnd());
        int from = Math.min(a, b), to = Math.max(a, b);
        android.text.Editable text = contentField.getText();
        String chosen = text.subSequence(from, to).toString();
        boolean lineStart = after.isEmpty() && from > 0 && text.charAt(from - 1) != '\n';
        text.replace(from, to, (lineStart ? "\n" : "") + before + chosen + after);
        contentField.setSelection(from + (lineStart ? 1 : 0) + before.length() + chosen.length());
        contentField.requestFocus();
    }

    private void links() {
        List<String> names = new ArrayList<>();
        Matcher m = WIKI.matcher(content);
        while (m.find()) if (!names.contains(m.group(1).trim())) names.add(m.group(1).trim());
        if (!names.isEmpty()) {
            body.addView(Ui.space(20));
            body.addView(Ui.label("Tautan"));
            body.addView(Ui.space(6));
            LinearLayout row = Ui.row();
            for (String name : names) {
                JSONObject target = find(name);
                row.addView(Ui.assist(name + (target == null ? " (baru)" : ""), v -> {
                    keep();
                    save();
                    JSONObject t = find(name);
                    if (t != null) act.push(new NoteScreen(J.str(t, "id"), courseId));
                    else {
                        JSONObject created = Study.addNote(courseId, name, "", "user");
                        act.push(new NoteScreen(J.str(created, "id"), courseId));
                    }
                }), Ui.margin(Ui.lp(-2, -2), 0, 0, 8, 0));
            }
            body.addView(Ui.hscroll(row));
        }
        List<JSONObject> back = new ArrayList<>();
        for (JSONObject n : Study.notes(courseId)) {
            if (J.str(n, "id").equals(noteId) || title.trim().isEmpty()) continue;
            Matcher bm = WIKI.matcher(J.str(n, "content"));
            while (bm.find()) if (bm.group(1).trim().equalsIgnoreCase(title.trim())) {
                back.add(n);
                break;
            }
        }
        if (!back.isEmpty()) {
            body.addView(Ui.space(20));
            body.addView(Ui.label("Disebut di"));
            body.addView(Ui.space(6));
            for (JSONObject n : back) {
                LinearLayout card = Ui.tappable(Ui.card(), v -> act.push(new NoteScreen(J.str(n, "id"), courseId)));
                card.addView(Ui.text(J.str(n, "title"), 15, Ui.ink));
                body.addView(card, Ui.margin(Ui.fill(), 0, 0, 0, 8));
            }
        }
    }

    private JSONObject find(String name) {
        for (JSONObject n : Study.notes(courseId)) if (J.str(n, "title").trim().equalsIgnoreCase(name)) return n;
        return null;
    }

    private void history() {
        if (noteId == null) {
            Ui.toast("Catatan belum tersimpan.");
            return;
        }
        List<JSONObject> versions = Db.all("note_versions", r -> noteId.equals(r.optString("note_id")));
        versions.sort((x, y) -> Long.compare(y.optLong("created_at"), x.optLong("created_at")));
        if (versions.isEmpty()) {
            Ui.toast("Belum ada versi lama.");
            return;
        }
        String[] labels = new String[versions.size()];
        for (int i = 0; i < labels.length; i++) {
            String body = J.str(versions.get(i), "content").replace('\n', ' ');
            labels[i] = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(new java.util.Date(versions.get(i).optLong("created_at")))
                    + "\n" + (body.length() > 60 ? body.substring(0, 60) + "..." : body);
        }
        Ui.menu(labels, which -> Ui.confirm("Pulihkan versi ini? Isi saat ini disimpan sebagai versi lama.", () -> {
            JSONObject v = versions.get(which);
            title = J.str(v, "title");
            content = J.str(v, "content");
            save();
            rebuild();
        }));
    }

    private void keep() {
        if (titleField != null) title = titleField.getText().toString();
        if (contentField != null) content = contentField.getText().toString();
    }

    private JSONObject save() {
        if (title.trim().isEmpty() && content.trim().isEmpty()) return null;
        if (noteId == null) {
            noteId = J.str(Study.addNote(courseId, title, content, "user"), "id");
            return Db.get("notes", noteId);
        }
        JSONObject old = Db.get("notes", noteId);
        if (old != null && !J.str(old, "content").isEmpty() && !J.str(old, "content").equals(content)) snapshot(old);
        return Db.patch("notes", noteId, "title", title.trim().isEmpty() ? "Catatan" : title.trim(), "content", content, "updated_at", Study.now());
    }

    private void snapshot(JSONObject old) {
        List<JSONObject> versions = Db.all("note_versions", r -> noteId.equals(r.optString("note_id")));
        versions.sort((x, y) -> Long.compare(y.optLong("created_at"), x.optLong("created_at")));
        long now = System.currentTimeMillis();
        if (!versions.isEmpty() && now - versions.get(0).optLong("created_at") < 5 * 60_000L) return;
        Db.put("note_versions", J.obj("id", Db.id("ver"), "note_id", noteId, "course_id", courseId, "title", J.str(old, "title"),
                "content", J.str(old, "content"), "created_at", now));
        for (int i = 19; i < versions.size(); i++) Db.delete("note_versions", J.str(versions.get(i), "id"));
    }

    @Override
    protected void onHide() {
        keep();
        save();
    }
}
