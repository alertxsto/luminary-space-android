package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ExamScreen extends Screen {
    private final String courseId;
    private final Set<String> chosen = new HashSet<>();
    private int essays = 3;
    private List<JSONObject> questions;
    private final List<String> answers = new ArrayList<>();
    private int at;
    private LinearLayout stage;

    public ExamScreen(String courseId) {
        this.courseId = courseId;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar("Simulasi ujian", () -> act.pop()));
        stage = Ui.col();
        Ui.pad(stage, 16, 4, 16, 24);
        page.addView(Ui.scroll(stage), new LinearLayout.LayoutParams(-1, 0, 1));
        setup();
        return page;
    }

    private void setup() {
        stage.removeAllViews();
        stage.addView(Ui.heading("Pilih paket soal"));
        stage.addView(Ui.space(6));
        List<JSONObject> quizzes = Study.of("quiz_sets", courseId);
        if (quizzes.isEmpty()) stage.addView(Ui.small("Belum ada kuis. Minta Study Agent membuatkan kuis dulu."));
        for (JSONObject q : quizzes) {
            String id = J.str(q, "id");
            boolean on = chosen.contains(id);
            LinearLayout row = Ui.tappable(Ui.card(), v -> {
                if (!chosen.remove(id)) chosen.add(id);
                setup();
            });
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            if (on) row.setBackground(Ui.box(Ui.pc, 0, 16));
            com.google.android.material.checkbox.MaterialCheckBox box = new com.google.android.material.checkbox.MaterialCheckBox(act);
            box.setChecked(on);
            box.setClickable(false);
            row.addView(box);
            LinearLayout text = Ui.col();
            text.addView(Ui.text(J.str(q, "title"), 15, on ? Ui.onPc : Ui.ink));
            text.addView(Ui.small(J.arr(q, "questions").length() + " soal"));
            row.addView(text, Ui.weight(1));
            stage.addView(row, Ui.margin(Ui.fill(), 0, 0, 0, 8));
        }
        stage.addView(Ui.space(10));
        stage.addView(Ui.heading("Soal esai dari flashcard"));
        LinearLayout counts = Ui.row();
        for (int n : new int[]{0, 3, 5, 10})
            counts.addView(Ui.chip(String.valueOf(n), n == essays, v -> {
                essays = n;
                setup();
            }), Ui.margin(Ui.lp(-2, -2), 0, 6, 8, 0));
        stage.addView(counts);
        stage.addView(Ui.space(18));
        stage.addView(Ui.button("Mulai ujian", v -> start()), Ui.lp(-1, Ui.dp(52)));
    }

    private void start() {
        questions = new ArrayList<>();
        for (String id : chosen) {
            JSONObject quiz = Db.get("quiz_sets", id);
            for (JSONObject q : J.list(quiz, "questions"))
                questions.add(J.obj("type", "mcq", "question", J.str(q, "question"), "options", J.arr(q, "options"),
                        "correct", q.has("correctIndex") ? q.optInt("correctIndex") : q.optInt("correct_index"), "explanation", J.str(q, "explanation")));
        }
        List<JSONObject> cards = Study.of("flashcards", courseId);
        Collections.shuffle(cards);
        for (int i = 0; i < Math.min(essays, cards.size()); i++)
        {
            String front = J.str(cards.get(i), "front"), back = J.str(cards.get(i), "back");
            if (Cloze.is(front)) {
                back = back.isEmpty() ? Cloze.answers(front) : back + ", " + Cloze.answers(front);
                front = Cloze.masked(front);
            }
            questions.add(J.obj("type", "essay", "question", front, "reference", back));
        }
        if (questions.isEmpty()) {
            Ui.toast("Pilih paket soal atau jumlah esai dulu.");
            return;
        }
        answers.clear();
        for (int i = 0; i < questions.size(); i++) answers.add("");
        at = 0;
        ask();
    }

    private void ask() {
        stage.removeAllViews();
        if (at >= questions.size()) {
            result();
            return;
        }
        JSONObject q = questions.get(at);
        com.google.android.material.progressindicator.LinearProgressIndicator bar = new com.google.android.material.progressindicator.LinearProgressIndicator(act);
        bar.setMax(questions.size());
        bar.setProgressCompat(at + 1, true);
        stage.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        stage.addView(Ui.space(8));
        stage.addView(Ui.small("Soal " + (at + 1) + " dari " + questions.size()));
        stage.addView(Ui.space(6));
        stage.addView(Md.view(J.str(q, "question"), 16));
        stage.addView(Ui.space(12));
        if (J.str(q, "type").equals("mcq")) {
            List<String> options = J.strings(J.arr(q, "options"));
            for (int i = 0; i < options.size(); i++) {
                int index = i;
                LinearLayout row = Ui.tappable(Ui.card(), v -> {
                    answers.set(at, String.valueOf(index));
                    at++;
                    ask();
                });
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                TextView letter = Ui.text(String.valueOf((char) ('A' + i)), 14, Ui.onSc);
                letter.setGravity(android.view.Gravity.CENTER);
                letter.setBackground(Ui.box(Ui.sc, 0, 20));
                row.addView(letter, Ui.margin(Ui.lp(Ui.dp(32), Ui.dp(32)), 0, 0, 14, 0));
                row.addView(Md.passive(options.get(i), 15), Ui.weight(1));
                stage.addView(row, Ui.margin(Ui.fill(), 0, 0, 0, 8));
            }
        } else {
            EditText field = Ui.area("Jawabanmu", "", 6);
            stage.addView(field, Ui.fill());
            stage.addView(Ui.space(10));
            stage.addView(Ui.button("Lanjut", v -> {
                answers.set(at, field.getText().toString());
                at++;
                ask();
            }), Ui.lp(-1, Ui.dp(52)));
        }
    }

    private void result() {
        int mcqTotal = 0, mcqRight = 0, essayCount = 0, essayPoints = 0;
        StringBuilder review = new StringBuilder();
        for (int i = 0; i < questions.size(); i++) {
            JSONObject q = questions.get(i);
            if (J.str(q, "type").equals("mcq")) {
                mcqTotal++;
                boolean right = answers.get(i).equals(String.valueOf(q.optInt("correct")));
                if (right) mcqRight++;
                else review.append("• ").append(J.str(q, "question")).append("\n  Jawaban benar: ").append(J.strings(J.arr(q, "options")).get(q.optInt("correct"))).append("\n\n");
            } else {
                essayCount++;
                JSONObject grade = Study.gradeEssay(answers.get(i), J.str(q, "reference"));
                essayPoints += grade.optInt("score");
                if (grade.optInt("score") < 70)
                    review.append("• ").append(J.str(q, "question")).append("\n  ").append(J.str(grade, "feedback")).append("\n  Acuan: ").append(J.str(q, "reference")).append("\n\n");
            }
        }
        int percent = (mcqRight * 100 + essayPoints) / questions.size();
        LinearLayout hero = Ui.card();
        hero.setBackground(Ui.box(percent >= 70 ? Ui.pc : Ui.sc, 0, 28));
        hero.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        Ui.pad(hero, 20, 28, 20, 28);
        int heroInk = percent >= 70 ? Ui.onPc : Ui.onSc;
        hero.addView(Ui.text(percent + "%", 48, heroInk));
        hero.addView(Ui.text("Pilihan ganda " + mcqRight + "/" + mcqTotal + (essayCount > 0 ? "  ·  esai rata-rata " + essayPoints / essayCount + "%" : ""), 14, heroInk));
        stage.addView(hero, Ui.fill());
        stage.addView(Ui.space(8));
        stage.addView(Ui.small("Esai dinilai dari kecocokan kata kunci dengan jawaban acuan, jadi anggap sebagai gambaran kasar."));
        if (review.length() > 0) {
            stage.addView(Ui.space(16));
            stage.addView(Ui.heading("Perlu diulang"));
            stage.addView(Ui.space(6));
            LinearLayout reviewCard = Ui.card();
            reviewCard.addView(Ui.body(review.toString().trim()));
            stage.addView(reviewCard, Ui.fill());
        }
        stage.addView(Ui.space(16));
        stage.addView(Ui.button("Selesai", v -> act.pop()), Ui.lp(-1, Ui.dp(52)));
    }
}
