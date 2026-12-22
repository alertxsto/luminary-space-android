package com.example.luminaryspace.ui;

import android.annotation.SuppressLint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.example.luminaryspace.data.Blobs;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Formula;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Widgets {
    private Widgets() {
    }

    public static View build(MainActivity act, ChatPane chat, JSONObject w) {
        switch (J.str(w, "type")) {
            case "quiz": {
                JSONObject quiz = Db.get("quiz_sets", J.str(w, "quizId"));
                LinearLayout box = Ui.card();
                box.addView(Ui.heading(J.str(w, "title")));
                box.addView(Ui.space(6));
                box.addView(QuizView.build(quiz != null ? quiz : J.obj("id", "", "course_id", "", "questions", J.arr(w, "questions")), null));
                return box;
            }
            case "flashcards": {
                List<JSONObject> cards = Study.cards(J.str(w, "deckId"));
                LinearLayout box = Ui.card();
                box.addView(Ui.heading(J.str(w, "title")));
                box.addView(Ui.small(J.arr(w, "cards").length() + " kartu tersimpan di Latihan"));
                for (JSONObject c : J.list(w, "cards").subList(0, Math.min(3, J.arr(w, "cards").length()))) {
                    box.addView(Ui.space(6));
                    box.addView(Ui.text("• " + J.str(c, "front"), 14, Ui.ink2));
                }
                box.addView(Ui.space(10));
                List<String> ids = new ArrayList<>();
                for (JSONObject c : cards) ids.add(J.str(c, "id"));
                box.addView(Ui.button("Belajar sekarang", v -> {
                    if (!ids.isEmpty()) act.push(new CardsScreen(J.str(w, "title"), ids));
                }), Ui.fill());
                return box;
            }
            case "concept_map": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading(J.str(w, "title")));
                TextView root = Ui.text(J.str(w, "root"), 15, Ui.hiOn);
                root.setTypeface(Typeface.DEFAULT_BOLD);
                Ui.pad(root, 12, 8, 12, 8);
                root.setBackground(Ui.box(Ui.hi, 0, 10));
                box.addView(Ui.space(8));
                box.addView(root);
                for (JSONObject b : J.list(w, "branches")) {
                    LinearLayout branch = Ui.col();
                    Ui.pad(branch, 12, 8, 0, 4);
                    branch.addView(Ui.text("▸ " + J.str(b, "label"), 14.5f, Ui.ink));
                    if (!J.str(b, "summary").isEmpty()) branch.addView(Ui.small(J.str(b, "summary")));
                    for (String child : J.strings(J.arr(b, "children"))) {
                        TextView t = Ui.text("   – " + child, 13.5f, Ui.ink2);
                        branch.addView(t);
                    }
                    box.addView(branch);
                }
                return box;
            }
            case "step_guide": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading(J.str(w, "title")));
                if (!J.str(w, "goal").isEmpty()) box.addView(Ui.body(J.str(w, "goal")));
                int n = 1;
                for (JSONObject s : J.list(w, "steps")) {
                    box.addView(Ui.space(10));
                    box.addView(Ui.text(n++ + ". " + J.str(s, "title"), 14.5f, Ui.ink));
                    box.addView(Md.view(J.str(s, "explanation"), 14));
                    if (!J.str(s, "formula_or_code").isEmpty()) {
                        TextView code = Md.view("```\n" + J.str(s, "formula_or_code") + "\n```", 13);
                        box.addView(code);
                    }
                    if (!J.str(s, "tip").isEmpty()) box.addView(Ui.small("Tips: " + J.str(s, "tip")));
                }
                return box;
            }
            case "comparison": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading(J.str(w, "title")));
                List<String> items = J.strings(J.arr(w, "items"));
                StringBuilder md = new StringBuilder("| Aspek |");
                for (String i : items) md.append(' ').append(i).append(" |");
                md.append("\n|---|");
                for (int i = 0; i < items.size(); i++) md.append("---|");
                for (JSONObject c : J.list(w, "criteria")) {
                    md.append("\n| ").append(J.str(c, "aspect")).append(" |");
                    for (String v : J.strings(J.arr(c, "values"))) md.append(' ').append(v.replace("|", "/")).append(" |");
                }
                box.addView(Ui.space(6));
                box.addView(Ui.hscroll(Md.view(md.toString(), 13.5f)));
                if (!J.str(w, "takeaway").isEmpty()) {
                    box.addView(Ui.space(8));
                    box.addView(Md.view("**Kesimpulan:** " + J.str(w, "takeaway"), 14));
                }
                return box;
            }
            case "diagram": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading(J.str(w, "title")));
                String source = J.str(w, "mermaid");
                box.addView(web("<pre class='mermaid'>" + android.text.TextUtils.htmlEncode(source) + "</pre>"
                        + "<script src='https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.min.js'></script>"
                        + "<script>mermaid.initialize({startOnLoad:true,theme:'" + (Ui.dark ? "dark" : "default") + "'});</script>", 300, true));
                if (!J.str(w, "caption").isEmpty()) box.addView(Ui.small(J.str(w, "caption")));
                box.addView(Ui.small("Diagram butuh internet untuk digambar. Sumbernya:"));
                box.addView(Md.view("```\n" + source + "\n```", 12));
                return box;
            }
            case "interactive_visual": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading(J.str(w, "title")));
                box.addView(web(J.str(w, "html"), 360, false));
                if (!J.str(w, "explanation").isEmpty()) box.addView(Ui.small(J.str(w, "explanation")));
                return box;
            }
            case "interactive_trace":
                return trace(w);
            case "formula_explorer":
                return formula(w);
            case "code_exercise":
                return LabPane.exercise(w);
            case "roadmap_updated": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading("Roadmap diperbarui · " + w.optInt("count") + " topik"));
                for (JSONObject i : J.list(w, "items")) box.addView(Ui.small("• " + J.str(i, "title")));
                return box;
            }
            case "choices": {
                LinearLayout box = Ui.card();
                box.addView(Md.view(J.str(w, "prompt"), 14.5f));
                for (JSONObject c : J.list(w, "choices")) {
                    box.addView(Ui.space(8));
                    LinearLayout b = Ui.col();
                    Ui.pad(b, 12, 10, 12, 10);
                    b.setBackground(Ui.box(0, Ui.border, 10));
                    b.addView(Ui.text(J.str(c, "label"), 14.5f, Ui.ink));
                    if (!J.str(c, "description").isEmpty()) b.addView(Ui.small(J.str(c, "description")));
                    b.setOnClickListener(v -> chat.send(J.str(c, "reply").isEmpty() ? J.str(c, "label") : J.str(c, "reply")));
                    box.addView(b, Ui.fill());
                }
                return box;
            }
            case "note_saved": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading("Catatan tersimpan"));
                box.addView(Ui.small(J.str(w, "title")));
                box.addView(Ui.space(8));
                box.addView(Ui.ghost("Buka catatan", v -> act.push(new NoteScreen(J.str(w, "noteId")))), Ui.fill());
                return box;
            }
            case "resource_downloaded": {
                LinearLayout box = Ui.card();
                box.addView(Ui.heading("Masuk ke Materi"));
                box.addView(Ui.small(J.str(w, "title") + (w.optInt("pageCount") > 0 ? " · " + w.optInt("pageCount") + " hal." : "")));
                box.addView(Ui.space(8));
                box.addView(Ui.ghost("Buka", v -> act.push(new ReaderScreen(J.str(w, "materialId"), 1))), Ui.fill());
                return box;
            }
            case "web_resources":
                return resources(act, chat, w);
            case "library_proposal":
                return proposal(chat, w);
            default:
                return Ui.small("");
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private static View web(String body, int heightDp, boolean zoom) {
        WebView web = new WebView(Ui.cx);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setBuiltInZoomControls(zoom);
        s.setDisplayZoomControls(false);
        web.setBackgroundColor(Ui.dark ? 0xFF16181D : 0xFFFFFFFF);
        String html = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head><body style='margin:8px;font-family:sans-serif;color:"
                + (Ui.dark ? "#eee" : "#111") + "'>" + body + "</body></html>";
        web.loadDataWithBaseURL("https://luminary.local/", html, "text/html", "UTF-8", null);
        web.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(heightDp)));
        return web;
    }

    private static View trace(JSONObject w) {
        List<JSONObject> frames = J.list(w, "frames");
        LinearLayout box = Ui.card();
        box.addView(Ui.heading(J.str(w, "title")));
        if (!J.str(w, "subtitle").isEmpty()) box.addView(Ui.small(J.str(w, "subtitle")));
        if (frames.isEmpty()) return box;
        LinearLayout stage = Ui.col();
        SeekBar bar = new SeekBar(Ui.cx);
        bar.setMax(frames.size() - 1);
        TextView label = Ui.text("", 13.5f, Ui.ink);
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            JSONObject f = frames.get(bar.getProgress());
            label.setText("Langkah " + (bar.getProgress() + 1) + " / " + frames.size() + "  ·  " + J.str(f, "label"));
            stage.removeAllViews();
            StringBuilder lines = new StringBuilder();
            for (String l : J.strings(J.arr(f, "terminal_lines"))) lines.append(l).append('\n');
            TextView term = Ui.text(lines.toString().trim(), 12.5f, 0xFFD6DEEB);
            term.setTypeface(Typeface.MONOSPACE);
            Ui.pad(term, 10, 8, 10, 8);
            term.setBackground(Ui.box(0xFF11151C, 0, 10));
            stage.addView(term, Ui.fill());
            for (JSONObject v : J.list(f, "state_vars")) {
                TextView t = Ui.text(J.str(v, "key") + " = " + J.str(v, "value"), 13, v.optBoolean("highlight") ? Ui.hiInk : Ui.ink2);
                t.setTypeface(Typeface.MONOSPACE);
                stage.addView(t);
            }
            if (!J.str(f, "note").isEmpty()) {
                stage.addView(Ui.space(4));
                stage.addView(Ui.small(J.str(f, "note")));
            }
        };
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                draw[0].run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        LinearLayout controls = Ui.row();
        controls.addView(Ui.ghost("‹", v -> bar.setProgress(Math.max(0, bar.getProgress() - 1))));
        controls.addView(label, Ui.margin(Ui.weight(1), 10, 0, 10, 0));
        controls.addView(Ui.ghost("›", v -> bar.setProgress(Math.min(bar.getMax(), bar.getProgress() + 1))));
        box.addView(Ui.space(8));
        box.addView(controls, Ui.fill());
        box.addView(bar, Ui.fill());
        box.addView(stage, Ui.fill());
        draw[0].run();
        return box;
    }

    private static View formula(JSONObject w) {
        LinearLayout box = Ui.card();
        box.addView(Ui.heading(J.str(w, "title")));
        box.addView(Md.view("$$" + J.str(w, "latex") + "$$", 16));
        Map<String, Double> values = new HashMap<>();
        TextView result = Ui.text("", 18, Ui.hiInk);
        result.setTypeface(Typeface.DEFAULT_BOLD);
        Runnable compute = () -> {
            try {
                double v = Formula.eval(J.str(w, "expression"), values);
                result.setText(J.str(w, "result_label") + " = " + (Math.abs(v) >= 1e6 || (v != 0 && Math.abs(v) < 1e-3) ? String.format(Locale.US, "%.4g", v)
                        : String.format(Locale.US, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "")) + " " + J.str(w, "result_unit"));
            } catch (RuntimeException e) {
                result.setText("Tidak bisa dihitung: " + e.getMessage());
            }
        };
        for (JSONObject variable : J.list(w, "variables")) {
            double min = variable.optDouble("min"), max = variable.optDouble("max"), step = variable.optDouble("step", (max - min) / 100);
            if (step <= 0) step = (max - min) / 100;
            double stepSize = step;
            values.put(J.str(variable, "symbol"), variable.optDouble("default_value", min));
            TextView name = Ui.text("", 13.5f, Ui.ink);
            SeekBar bar = new SeekBar(Ui.cx);
            int steps = (int) Math.max(1, Math.round((max - min) / stepSize));
            bar.setMax(steps);
            bar.setProgress((int) Math.round((values.get(J.str(variable, "symbol")) - min) / stepSize));
            Runnable label = () -> name.setText(J.str(variable, "label") + " (" + J.str(variable, "symbol") + ") = " + values.get(J.str(variable, "symbol")) + " " + J.str(variable, "unit"));
            label.run();
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar s, int p, boolean user) {
                    values.put(J.str(variable, "symbol"), Math.round((min + p * stepSize) * 1e6) / 1e6);
                    label.run();
                    compute.run();
                }

                @Override
                public void onStartTrackingTouch(SeekBar s) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar s) {
                }
            });
            box.addView(Ui.space(6));
            box.addView(name);
            box.addView(bar, Ui.fill());
        }
        compute.run();
        box.addView(Ui.space(8));
        box.addView(result);
        if (!J.str(w, "explanation").isEmpty()) box.addView(Md.view(J.str(w, "explanation"), 13.5f));
        return box;
    }

    private static View resources(MainActivity act, ChatPane chat, JSONObject w) {
        LinearLayout box = Ui.card();
        box.addView(Ui.heading(J.str(w, "title")));
        for (JSONObject r : J.list(w, "resources")) {
            box.addView(Ui.space(10));
            box.addView(Ui.text(J.str(r, "title"), 14.5f, Ui.ink));
            if (!J.str(r, "snippet").isEmpty()) box.addView(Ui.small(J.str(r, "snippet")));
            LinearLayout actions = Ui.row();
            actions.addView(Ui.ghost("Buka", v -> act.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(J.str(r, "url"))))),
                    Ui.margin(Ui.lp(-2, -2), 0, 4, 8, 0));
            actions.addView(Ui.button("Unduh ke Materi", v -> {
                Ui.toast("Mengunduh...");
                Bg.run(() -> Study.fromUrl(chat.courseId(), J.str(r, "url"), J.str(r, "title"), J.str(r, "category", "book"), !r.optBoolean("is_pdf"), true),
                        m -> Ui.toast(J.str(m, "title") + " masuk ke Materi."));
            }), Ui.margin(Ui.lp(-2, -2), 0, 4, 0, 0));
            box.addView(actions);
        }
        return box;
    }

    private static View proposal(ChatPane chat, JSONObject w) {
        LinearLayout box = Ui.card();
        box.addView(Ui.heading("Masukkan ke Perpustakaan?"));
        box.addView(Ui.small(J.str(w, "filename")));
        boolean ok = w.optBoolean("relevant");
        box.addView(Ui.space(6));
        box.addView(Ui.badge(w.optBoolean("isDuplicate") ? "Sudah ada" : ok ? "Cocok" : "Kurang cocok", ok ? Ui.ok : Ui.muted));
        if (!J.str(w, "reason").isEmpty()) {
            box.addView(Ui.space(6));
            box.addView(Ui.body(J.str(w, "reason")));
        }
        if (ok) {
            box.addView(Ui.space(10));
            box.addView(Ui.button("Tambahkan", v -> {
                Bg.run(() -> {
                    File file = Blobs.load(J.str(w, "attachmentId"));
                    if (file == null) throw new Exception("File lampiran tidak ada.");
                    try (FileInputStream in = new FileInputStream(file)) {
                        JSONObject a = Db.get("session_attachments", J.str(w, "attachmentId"));
                        JSONObject m = Study.addMaterial(chat.courseId(), in, J.str(a, "filename"), J.str(w, "suggestedTitle"), J.str(w, "suggestedCategory"), true, "");
                        Db.patch("session_attachments", J.str(w, "attachmentId"), "promoted_material_id", J.str(m, "id"));
                        return m;
                    }
                }, m -> Ui.toast("Ditambahkan ke Materi."));
            }), Ui.fill());
        }
        return box;
    }
}
