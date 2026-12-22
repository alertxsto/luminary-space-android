package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.List;

public class CoursesScreen extends Screen {
    private LinearLayout list;

    @Override
    protected boolean tab() {
        return true;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar("Mata kuliah", null));
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 96);
        page.addView(Ui.scroll(list), new LinearLayout.LayoutParams(-1, 0, 1));
        return Ui.withFab(page, "Mata kuliah", com.example.luminaryspace.R.drawable.ic_add, v -> act.push(new CourseFormScreen(null)));
    }

    @Override
    protected void onShow() {
        list.removeAllViews();
        List<JSONObject> courses = Study.courses();
        if (courses.isEmpty()) {
            list.addView(Ui.empty(com.example.luminaryspace.R.drawable.ic_book, "Belum ada mata kuliah", "Tambahkan mata kuliah pertamamu, lalu unggah materi PDF-nya."), Ui.fill());
            return;
        }
        for (JSONObject c : courses) {
            String id = J.str(c, "id");
            int color = Ui.color(J.str(c, "color"), Ui.hi);
            LinearLayout card = Ui.tappable(Ui.card(), v -> act.push(new CourseScreen(id, 0)));
            LinearLayout head = Ui.row();
            head.addView(Ui.leading(com.example.luminaryspace.R.drawable.ic_book, Ui.tint(color, 48), color));
            LinearLayout text = Ui.col();
            text.addView(Ui.heading(J.str(c, "name")));
            String sub = (J.str(c, "code") + " " + J.str(c, "semester") + " " + J.str(c, "lecturer")).trim().replaceAll("\\s+", " · ");
            if (!sub.isEmpty()) text.addView(Ui.small(sub));
            List<JSONObject> topics = Study.roadmap(id);
            int done = 0;
            for (JSONObject t : topics) if (J.str(t, "status").equals("mastered")) done++;
            text.addView(Ui.small(Study.of("materials", id).size() + " materi · " + done + "/" + topics.size() + " topik · " + Study.of("notes", id).size() + " catatan"));
            head.addView(text, Ui.weight(1));
            int due = Study.dueCards(id);
            if (due > 0) head.addView(Ui.badge(due + " kartu", Ui.hiInk));
            card.addView(head);
            list.addView(card, Ui.margin(Ui.fill(), 0, 0, 0, 10));
        }
    }
}
