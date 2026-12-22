package com.example.luminaryspace.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

public class SearchScreen extends Screen {
    private final String courseId;
    private LinearLayout results;

    public SearchScreen(String courseId) {
        this.courseId = courseId;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar("Cari", () -> act.pop()));
        EditText q = Ui.input("Cari materi, halaman PDF, catatan, topik", "");
        LinearLayout box = Ui.col();
        Ui.pad(box, 16, 0, 16, 8);
        box.addView(q, Ui.fill());
        page.addView(box);
        results = Ui.col();
        Ui.pad(results, 16, 0, 16, 16);
        page.addView(Ui.scroll(results), new LinearLayout.LayoutParams(-1, 0, 1));
        q.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String text = s.toString().trim();
                Bg.run(() -> find(text), rows -> show(rows, text));
            }
        });
        q.requestFocus();
        show(new java.util.ArrayList<>(), "");
        return page;
    }

    private List<JSONObject> find(String q) {
        List<JSONObject> out = new java.util.ArrayList<>();
        if (q.length() < 2) return out;
        String lower = q.toLowerCase(Locale.ROOT);
        for (JSONObject hit : Study.searchPages(q, courseId, null, 12))
            out.add(J.obj("kind", "page", "title", J.str(hit, "material_title") + " · hal. " + hit.optInt("page_num"), "detail", J.str(hit, "snippet"),
                    "material_id", J.str(hit, "material_id"), "page", hit.optInt("page_num")));
        for (JSONObject m : Db.all("materials", m -> (courseId == null || courseId.equals(m.optString("course_id")))
                && (J.str(m, "title").toLowerCase(Locale.ROOT).contains(lower) || J.str(m, "filename").toLowerCase(Locale.ROOT).contains(lower))))
            out.add(J.obj("kind", "material", "title", J.str(m, "title"), "detail", J.str(m, "filename"), "material_id", J.str(m, "id"), "page", 1));
        for (JSONObject n : Db.all("notes", n -> (courseId == null || courseId.equals(n.optString("course_id")))
                && (J.str(n, "title").toLowerCase(Locale.ROOT).contains(lower) || J.str(n, "content").toLowerCase(Locale.ROOT).contains(lower))))
            out.add(J.obj("kind", "note", "title", J.str(n, "title"), "detail", J.str(n, "content").substring(0, Math.min(140, J.str(n, "content").length())), "note_id", J.str(n, "id")));
        for (JSONObject c : Db.all("flashcards", c -> J.str(c, "front").toLowerCase(Locale.ROOT).contains(lower) || J.str(c, "back").toLowerCase(Locale.ROOT).contains(lower))) {
            JSONObject deck = Db.get("flashcard_decks", J.str(c, "deck_id"));
            if (deck == null || (courseId != null && !courseId.equals(deck.optString("course_id")))) continue;
            out.add(J.obj("kind", "card", "title", Cloze.masked(J.str(c, "front")).replace("**", ""), "detail", J.str(deck, "title"), "deck_id", J.str(deck, "id")));
        }
        for (JSONObject r : Db.all("roadmap_items", r -> (courseId == null || courseId.equals(r.optString("course_id")))
                && (J.str(r, "title").toLowerCase(Locale.ROOT).contains(lower) || J.str(r, "description").toLowerCase(Locale.ROOT).contains(lower))))
            out.add(J.obj("kind", "topic", "title", J.str(r, "title"), "detail", J.str(r, "description"), "course_id", J.str(r, "course_id")));
        return out;
    }

    private void show(List<JSONObject> rows, String q) {
        results.removeAllViews();
        if (q.length() < 2) {
            results.addView(Ui.empty(com.example.luminaryspace.R.drawable.ic_search, "Cari apa saja", "Materi, isi halaman PDF, catatan, kartu, dan topik."), Ui.fill());
            return;
        }
        if (rows.isEmpty()) {
            results.addView(Ui.empty(com.example.luminaryspace.R.drawable.ic_search, "Tidak ada hasil", "Tidak ada yang cocok dengan \"" + q + "\"."), Ui.fill());
            return;
        }
        for (JSONObject r : rows) {
            LinearLayout card = Ui.tappable(Ui.card(), v -> open(r));
            LinearLayout head = Ui.row();
            head.addView(Ui.badge(label(J.str(r, "kind")), Ui.hiInk));
            TextBox.add(head, Ui.text("  " + J.str(r, "title"), 15, Ui.ink));
            card.addView(head);
            if (!J.str(r, "detail").isEmpty()) {
                TextView detail = Ui.small(J.str(r, "detail").replace("\n", " "));
                detail.setMaxLines(2);
                detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(detail, Ui.margin(Ui.fill(), 0, 4, 0, 0));
            }
            results.addView(card, Ui.margin(Ui.fill(), 0, 0, 0, 8));
        }
    }

    private static final class TextBox {
        static void add(LinearLayout row, android.widget.TextView t) {
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(t, Ui.weight(1));
        }
    }

    private String label(String kind) {
        switch (kind) {
            case "page":
                return "Halaman";
            case "material":
                return "Materi";
            case "note":
                return "Catatan";
            case "card":
                return "Kartu";
            default:
                return "Topik";
        }
    }

    private void open(JSONObject r) {
        switch (J.str(r, "kind")) {
            case "note":
                act.push(new NoteScreen(J.str(r, "note_id")));
                break;
            case "card":
                act.push(new DeckScreen(J.str(r, "deck_id")));
                break;
            case "topic":
                act.push(new CourseScreen(J.str(r, "course_id"), 0));
                break;
            default:
                act.push(new ReaderScreen(J.str(r, "material_id"), r.optInt("page", 1)));
        }
    }
}
