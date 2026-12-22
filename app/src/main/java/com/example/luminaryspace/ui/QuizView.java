package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.List;

public final class QuizView {
    private QuizView() {
    }

    public static View build(JSONObject quiz, Runnable finished) {
        List<JSONObject> questions = J.list(quiz, "questions");
        LinearLayout box = Ui.col();
        JSONObject answers = new JSONObject();
        int[] at = {0};
        int[] score = {0};
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            box.removeAllViews();
            if (questions.isEmpty()) {
                box.addView(Ui.body("Kuis ini belum punya soal."));
                return;
            }
            if (at[0] >= questions.size()) {
                int percent = score[0] * 100 / questions.size();
                LinearLayout hero = Ui.card();
                hero.setBackground(Ui.box(percent >= 70 ? Ui.pc : Ui.sc, 0, 28));
                hero.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                Ui.pad(hero, 20, 28, 20, 28);
                hero.addView(Ui.text(percent + "%", 48, percent >= 70 ? Ui.onPc : Ui.onSc));
                hero.addView(Ui.text(score[0] + " benar dari " + questions.size() + " soal", 15, percent >= 70 ? Ui.onPc : Ui.onSc));
                hero.addView(Ui.text(percent >= 70 ? "Hasil yang bagus." : "Masih ada yang perlu diulang.", 13, percent >= 70 ? Ui.onPc : Ui.onSc));
                box.addView(hero, Ui.fill());
                box.addView(Ui.space(16));
                box.addView(Ui.button("Ulangi", v -> {
                    at[0] = 0;
                    score[0] = 0;
                    draw[0].run();
                }), Ui.fill());
                if (finished != null) {
                    box.addView(Ui.space(8));
                    box.addView(Ui.tonal("Selesai", v -> finished.run()), Ui.fill());
                }
                return;
            }
            JSONObject q = questions.get(at[0]);
            com.google.android.material.progressindicator.LinearProgressIndicator bar = new com.google.android.material.progressindicator.LinearProgressIndicator(box.getContext());
            bar.setMax(questions.size());
            bar.setProgressCompat(at[0] + 1, true);
            box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
            box.addView(Ui.space(8));
            box.addView(Ui.small("Soal " + (at[0] + 1) + " dari " + questions.size()));
            box.addView(Ui.space(6));
            box.addView(Md.view(J.str(q, "question"), 16));
            box.addView(Ui.space(10));
            List<String> options = J.strings(J.arr(q, "options"));
            int correct = q.has("correctIndex") ? q.optInt("correctIndex") : q.optInt("correct_index");
            boolean[] locked = {false};
            LinearLayout[] rows = new LinearLayout[options.size()];
            for (int i = 0; i < options.size(); i++) {
                int index = i;
                LinearLayout row = Ui.card();
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                TextView letter = Ui.text(String.valueOf((char) ('A' + i)), 14, Ui.onSc);
                letter.setGravity(android.view.Gravity.CENTER);
                letter.setBackground(Ui.box(Ui.sc, 0, 20));
                row.addView(letter, Ui.margin(Ui.lp(Ui.dp(32), Ui.dp(32)), 0, 0, 14, 0));
                row.addView(Md.passive(options.get(i), 15), Ui.weight(1));
                rows[i] = row;
                row.setOnClickListener(v -> {
                    if (locked[0]) return;
                    locked[0] = true;
                    J.put(answers, String.valueOf(at[0]), index);
                    if (index == correct) score[0]++;
                    for (int k = 0; k < rows.length; k++) {
                        if (k == correct) rows[k].setBackground(Ui.box(Ui.tint(Ui.ok, 40), Ui.ok, 16));
                        else if (k == index) rows[k].setBackground(Ui.box(Ui.tint(Ui.danger, 40), Ui.danger, 16));
                    }
                    if (!J.str(q, "explanation").isEmpty()) {
                        box.addView(Ui.space(6));
                        box.addView(Md.view(J.str(q, "explanation"), 14));
                    }
                    box.addView(Ui.space(10));
                    boolean last = at[0] == questions.size() - 1;
                    box.addView(Ui.button(last ? "Lihat skor" : "Lanjut", b -> {
                        if (last) Study.saveAttempt(quiz, score[0], questions.size(), answers);
                        at[0]++;
                        draw[0].run();
                    }), Ui.lp(-1, Ui.dp(52)));
                });
                box.addView(row, Ui.margin(Ui.fill(), 0, 0, 0, 8));
            }
        };
        draw[0].run();
        return box;
    }
}
