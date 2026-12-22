package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;

import org.json.JSONObject;

public class QuizScreen extends Screen {
    private final String quizId;

    public QuizScreen(String quizId) {
        this.quizId = quizId;
    }

    @Override
    protected View create() {
        JSONObject quiz = Db.get("quiz_sets", quizId);
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar(quiz == null ? "" : J.str(quiz, "title"), () -> act.pop(),
                Ui.iconButton("⋯", v -> Ui.confirm("Hapus kuis ini?", () -> {
                    Db.delete("quiz_sets", quizId);
                    act.pop();
                }))));
        LinearLayout body = Ui.col();
        Ui.pad(body, 16, 4, 16, 24);
        if (quiz != null) body.addView(QuizView.build(quiz, () -> act.pop()));
        page.addView(Ui.scroll(body), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }
}
