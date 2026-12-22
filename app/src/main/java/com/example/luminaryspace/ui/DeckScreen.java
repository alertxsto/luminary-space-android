package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class DeckScreen extends Screen {
    private final String deckId;
    private LinearLayout list;

    public DeckScreen(String deckId) {
        this.deckId = deckId;
    }

    @Override
    protected View create() {
        JSONObject deck = Db.get("flashcard_decks", deckId);
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar(deck == null ? "" : J.str(deck, "title"), () -> act.pop(),
                Ui.iconButton("⋯", v -> Ui.menu(new String[]{"Ubah nama dek", "Impor kartu dari teks", "Impor dari CSV", "Ekspor CSV", "Hapus dek"}, which -> {
                    if (which == 0) Ui.ask("Nama dek", "Nama", J.str(deck, "title"), t -> {
                        if (!t.isEmpty()) Db.patch("flashcard_decks", deckId, "title", t);
                        rebuild();
                    });
                    else if (which == 1) importCards();
                    else if (which == 2) importCsv();
                    else if (which == 3) act.create("dek.csv", "text/csv", uri -> Bg.run(() -> {
                        StringBuilder csv = new StringBuilder("front,back,hint\n");
                        for (JSONObject c : Study.cards(deckId))
                            csv.append(cell(J.str(c, "front"))).append(',').append(cell(J.str(c, "back"))).append(',').append(cell(J.str(c, "hint"))).append('\n');
                        Study.write(act.getContentResolver().openOutputStream(uri), csv.toString());
                        return true;
                    }, ok -> Ui.toast("Tersimpan.")));
                    else Ui.confirm("Hapus dek beserta kartunya?", () -> {
                            Db.deleteWhere("flashcards", c -> deckId.equals(c.optString("deck_id")));
                            Db.delete("flashcard_decks", deckId);
                            act.pop();
                        });
                }))));
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 96);
        page.addView(Ui.scroll(list), new LinearLayout.LayoutParams(-1, 0, 1));
        return Ui.withFab(page, "Kartu", com.example.luminaryspace.R.drawable.ic_add, v -> edit(null));
    }

    private static String cell(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private static java.util.List<String[]> parseCsv(String text) {
        java.util.List<String[]> rows = new ArrayList<>();
        java.util.List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (c == '"') quoted = false;
                else cell.append(c);
            } else if (c == '"') quoted = true;
            else if (c == ',' || c == ';' || c == '\t') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                if (row.size() > 1 || !row.get(0).trim().isEmpty()) rows.add(row.toArray(new String[0]));
                row = new ArrayList<>();
            } else cell.append(c);
        }
        row.add(cell.toString());
        if (row.size() > 1 || !row.get(0).trim().isEmpty()) rows.add(row.toArray(new String[0]));
        return rows;
    }

    private void importCsv() {
        act.pick(new String[]{"text/csv", "text/comma-separated-values", "text/plain", "*/*"}, uris -> Bg.run(() -> {
            try (java.io.InputStream in = act.getContentResolver().openInputStream(uris.get(0))) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                com.example.luminaryspace.data.Blobs.copy(in, out);
                return parseCsv(out.toString("UTF-8"));
            }
        }, rows -> {
            if (!rows.isEmpty() && rows.get(0).length >= 2 && rows.get(0)[0].trim().equalsIgnoreCase("front")) rows.remove(0);
            java.util.List<String[]> valid = new ArrayList<>();
            for (String[] r : rows) if (r.length >= 2 && !r[0].trim().isEmpty() && (!r[1].trim().isEmpty() || Cloze.is(r[0]))) valid.add(r);
            if (valid.isEmpty()) {
                Ui.toast("Tidak ada baris yang bisa diimpor. Kolom: depan, belakang, petunjuk.");
                return;
            }
            StringBuilder preview = new StringBuilder();
            for (int i = 0; i < Math.min(5, valid.size()); i++) preview.append("• ").append(valid.get(i)[0].trim()).append("  →  ").append(valid.get(i)[1].trim()).append('\n');
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(act).setTitle(valid.size() + " kartu siap diimpor")
                    .setMessage(preview.toString().trim() + (valid.size() > 5 ? "\n..." : ""))
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Impor", (d, w) -> {
                        JSONObject deck = Db.get("flashcard_decks", deckId);
                        for (String[] r : valid) Study.newCard(deck, r[0].trim(), r[1].trim(), r.length > 2 ? r[2].trim() : "", "", 0);
                        Ui.toast(valid.size() + " kartu ditambahkan.");
                        onShow();
                    }).show();
        }));
    }

    private void importCards() {
        EditText text = Ui.area("Satu kartu per baris:\nPertanyaan :: Jawaban", "", 8);
        Ui.form("Impor kartu", text, "Impor", () -> {
            int n = Study.importCards(Db.get("flashcard_decks", deckId), text.getText().toString());
            Ui.toast(n + " kartu ditambahkan.");
            onShow();
        });
    }

    private void edit(JSONObject card) {
        LinearLayout form = Ui.col();
        EditText front = Ui.area("Depan (cloze: {{c1::jawaban}})", card == null ? "" : J.str(card, "front"), 2);
        EditText back = Ui.area("Belakang", card == null ? "" : J.str(card, "back"), 2);
        EditText hint = Ui.input("Petunjuk (opsional)", card == null ? "" : J.str(card, "hint"));
        form.addView(front, Ui.fill());
        form.addView(Ui.space(8));
        form.addView(back, Ui.fill());
        form.addView(Ui.space(8));
        form.addView(hint, Ui.fill());
        if (card != null) {
            form.addView(Ui.space(8));
            form.addView(Ui.danger("Hapus kartu", v -> {
                Db.delete("flashcards", J.str(card, "id"));
                onShow();
            }), Ui.fill());
        }
        Ui.form(card == null ? "Kartu baru" : "Ubah kartu", form, "Simpan", () -> {
            String f = front.getText().toString().trim(), b = back.getText().toString().trim();
            if (f.isEmpty() || (b.isEmpty() && !f.contains("{{c"))) return;
            if (card == null) Study.newCard(Db.get("flashcard_decks", deckId), f, b, hint.getText().toString(), "", 0);
            else Db.patch("flashcards", J.str(card, "id"), "front", f, "back", b, "hint", hint.getText().toString().trim());
            onShow();
        });
    }

    @Override
    protected void onShow() {
        list.removeAllViews();
        List<JSONObject> cards = Study.cards(deckId);
        long now = System.currentTimeMillis();
        List<String> due = new ArrayList<>(), all = new ArrayList<>();
        for (JSONObject c : cards) {
            all.add(J.str(c, "id"));
            if (c.optLong("next_review_at") <= now) due.add(J.str(c, "id"));
        }
        LinearLayout actions = Ui.row();
        actions.addView(Ui.button(due.isEmpty() ? "Belajar semua" : "Belajar " + due.size() + " kartu", v -> {
            List<String> ids = due.isEmpty() ? all : due;
            if (ids.isEmpty()) Ui.toast("Dek ini masih kosong.");
            else act.push(new CardsScreen("Belajar", ids));
        }), Ui.margin(Ui.weight(1), 0, 0, 6, 0));
        actions.addView(Ui.tonal("Mode kebut", v -> {
            if (all.isEmpty()) Ui.toast("Dek ini masih kosong.");
            else act.push(new CardsScreen("Mode kebut", all, true));
        }), Ui.margin(Ui.weight(1), 6, 0, 0, 0));
        list.addView(actions, Ui.fill());
        list.addView(Ui.space(12));
        list.addView(Ui.small(cards.size() + " kartu"));
        list.addView(Ui.space(6));
        for (JSONObject c : cards) {
            LinearLayout card = Ui.tappable(Ui.card(), v -> edit(c));
            card.addView(Ui.text(J.str(c, "front"), 14.5f, Ui.ink));
            card.addView(Ui.small(J.str(c, "back")));
            list.addView(card, Ui.margin(Ui.fill(), 0, 0, 0, 8));
        }
    }
}
