package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReviewScreen extends Screen {
    private LinearLayout list;

    @Override
    protected boolean tab() {
        return true;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar("Review", null));
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 16);
        page.addView(Ui.scroll(list), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    @Override
    protected void onShow() {
        list.removeAllViews();
        List<JSONObject> due = Db.all("flashcards", c -> c.optLong("next_review_at") <= System.currentTimeMillis());
        if (due.isEmpty()) {
            list.addView(Ui.empty(com.example.luminaryspace.R.drawable.ic_check, "Semua kartu sudah diulang", "Buat flashcard dari tab Latihan di tiap mata kuliah, atau minta Study Agent membuatkannya."), Ui.fill());
            return;
        }
        java.util.Map<String, List<String>> byCourse = new java.util.LinkedHashMap<>();
        for (JSONObject c : due) byCourse.computeIfAbsent(J.str(c, "course_id"), k -> new ArrayList<>()).add(J.str(c, "id"));
        List<String> all = new ArrayList<>();
        for (List<String> ids : byCourse.values()) all.addAll(ids);
        Collections.shuffle(all);
        LinearLayout hero = Ui.card();
        hero.setBackground(Ui.box(Ui.pc, 0, 24));
        Ui.pad(hero, 20, 18, 20, 18);
        hero.addView(Ui.text(due.size() + " kartu jatuh tempo", 22, Ui.onPc));
        hero.addView(Ui.text("Dari " + byCourse.size() + " mata kuliah", 14, Ui.onPc));
        hero.addView(Ui.space(14));
        LinearLayout go = Ui.row();
        go.addView(Ui.button("Mulai review", v -> act.push(new CardsScreen("Review", all.subList(0, Math.min(all.size(), 60))))));
        hero.addView(go);
        list.addView(hero, Ui.fill());
        list.addView(Ui.space(14));
        for (java.util.Map.Entry<String, List<String>> e : byCourse.entrySet()) {
            JSONObject course = Db.get("courses", e.getKey());
            if (course == null) continue;
            LinearLayout row = Ui.tappable(Ui.card(), v -> act.push(new CardsScreen(J.str(course, "name"), e.getValue())));
            LinearLayout line = Ui.row();
            line.addView(Ui.leading(com.example.luminaryspace.R.drawable.ic_layers, Ui.tint(Ui.color(J.str(course, "color"), Ui.hi), 48), Ui.color(J.str(course, "color"), Ui.hi)));
            line.addView(Ui.heading(J.str(course, "name")), Ui.weight(1));
            line.addView(Ui.badge(e.getValue().size() + " kartu", Ui.hiInk));
            row.addView(line);
            list.addView(row, Ui.margin(Ui.fill(), 0, 0, 0, 8));
        }
    }
}
