package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class PracticePane extends Screen {
    private final CourseScreen host;
    private LinearLayout list;

    PracticePane(CourseScreen host) {
        this.host = host;
    }

    @Override
    protected View create() {
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 24);
        return Ui.scroll(list);
    }

    private LinearLayout out;

    private void header(String title, String action, Runnable run) {
        out = Ui.card();
        Ui.pad(out, 16, 8, 8, 12);
        list.addView(out, Ui.margin(Ui.fill(), 0, 12, 0, 0));
        LinearLayout head = Ui.row();
        head.addView(Ui.heading(title), Ui.weight(1));
        if (action != null) head.addView(Ui.flat(action, v -> run.run()));
        else head.addView(Ui.space(40));
        out.addView(head, Ui.fill());
    }

    @Override
    protected void onShow() {
        String id = host.courseId;
        list.removeAllViews();
        int due = Study.dueCards(id);
        if (due > 0) {
            List<String> ids = new ArrayList<>();
            for (JSONObject c : Db.all("flashcards", c -> id.equals(c.optString("course_id")) && c.optLong("next_review_at") <= System.currentTimeMillis()))
                ids.add(J.str(c, "id"));
            LinearLayout banner = Ui.card();
            banner.setBackground(Ui.box(Ui.pc, 0, 24));
            Ui.pad(banner, 20, 16, 20, 16);
            banner.addView(Ui.text(due + " kartu jatuh tempo", 20, Ui.onPc));
            banner.addView(Ui.space(10));
            LinearLayout go = Ui.row();
            go.addView(Ui.button("Review sekarang", v -> act.push(new CardsScreen("Review", ids))));
            banner.addView(go);
            list.addView(banner, Ui.fill());
        }

        header("Flashcard", "Dek baru", () -> Ui.ask("Dek baru", "Nama dek", "", t -> {
            if (!t.isEmpty()) {
                Study.addDeck(id, t, "user");
                onShow();
            }
        }));
        List<JSONObject> decks = Study.sort(Study.of("flashcard_decks", id), d -> d.optLong("created_at"), true);
        if (decks.isEmpty()) out.addView(Ui.body("Belum ada dek."));
        for (JSONObject d : decks) {
            List<JSONObject> cards = Study.cards(J.str(d, "id"));
            long now = System.currentTimeMillis();
            int dueHere = 0;
            for (JSONObject c : cards) if (c.optLong("next_review_at") <= now) dueHere++;
            LinearLayout card = Ui.col();
            Ui.pad(card, 0, 8, 8, 8);
            card.setBackground(Ui.press());
            card.setOnClickListener(v -> act.push(new DeckScreen(J.str(d, "id"))));
            LinearLayout line = Ui.row();
            line.addView(Ui.leading(com.example.luminaryspace.R.drawable.ic_layers), Ui.margin(Ui.lp(Ui.dp(40), Ui.dp(40)), 0, 0, 14, 0));
            LinearLayout text = Ui.col();
            text.addView(Ui.heading(J.str(d, "title")));
            text.addView(Ui.small(cards.size() + " kartu"));
            line.addView(text, Ui.weight(1));
            if (dueHere > 0) line.addView(Ui.badge(dueHere + " jatuh tempo", Ui.hiInk));
            card.addView(line);
            out.addView(card, Ui.fill());
        }
        out.addView(Ui.tonal("Buat kartu dari catatan", v -> fromNotes(id)), Ui.fill());

        header("Kuis", null, null);
        List<JSONObject> quizzes = Study.newestFirst(Study.of("quiz_sets", id), "created_at");
        if (quizzes.isEmpty()) out.addView(Ui.body("Belum ada kuis. Ketik /kuis di chat Study Agent."));
        for (JSONObject q : quizzes) {
            List<JSONObject> attempts = Db.where("quiz_attempts", "quiz_id", J.str(q, "id"));
            int best = 0;
            for (JSONObject a : attempts) if (a.optInt("total") > 0) best = Math.max(best, a.optInt("score") * 100 / a.optInt("total"));
            LinearLayout card = Ui.col();
            Ui.pad(card, 0, 8, 8, 8);
            card.setBackground(Ui.press());
            card.setOnClickListener(v -> act.push(new QuizScreen(J.str(q, "id"))));
            card.addView(Ui.heading(J.str(q, "title")));
            card.addView(Ui.small(J.arr(q, "questions").length() + " soal" + (attempts.isEmpty() ? "" : "  ·  terbaik " + best + "%  ·  " + attempts.size() + "x dicoba")));
            out.addView(card, Ui.fill());
        }

        header("Ujian & contekan", null, null);
        out.addView(Ui.tonal("Simulasi ujian", v -> act.push(new ExamScreen(id))), Ui.fill());
        out.addView(Ui.space(8));
        out.addView(Ui.tonal("Lembar contekan dari catatan", v -> act.push(new CheatsheetScreen(id))), Ui.fill());
    }

    private void fromNotes(String courseId) {
        List<String[]> found = Study.noteCards(courseId);
        if (found.isEmpty()) {
            Ui.toast("Belum ada judul, definisi (**istilah**: arti), atau rumus $$ di catatan.");
            return;
        }
        String[] labels = new String[found.size()];
        boolean[] on = new boolean[found.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = found.get(i)[0];
            on[i] = true;
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(act).setTitle(found.size() + " kartu dari catatan")
                .setMultiChoiceItems(labels, on, (d, which, checked) -> on[which] = checked)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Buat dek", (d, w) -> {
                    JSONObject deck = Study.addDeck(courseId, "Dari catatan", "user");
                    int n = 0;
                    for (int i = 0; i < on.length; i++)
                        if (on[i]) {
                            Study.newCard(deck, found.get(i)[0], found.get(i)[1], "", "", 0);
                            n++;
                        }
                    Ui.toast(n + " kartu dibuat.");
                    onShow();
                }).show();
    }
}
