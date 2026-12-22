package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.List;

public class CheatsheetScreen extends Screen {
    private final String courseId;

    public CheatsheetScreen(String courseId) {
        this.courseId = courseId;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar("Lembar contekan", () -> act.pop()));
        LinearLayout body = Ui.col();
        Ui.pad(body, 16, 4, 16, 24);
        StringBuilder md = new StringBuilder();
        List<String[]> cards = Study.noteCards(courseId);
        StringBuilder formulas = new StringBuilder(), terms = new StringBuilder();
        for (String[] c : cards) {
            if (c[0].startsWith("Tuliskan rumus")) formulas.append("- ").append(c[0].replace("Tuliskan rumus untuk ", "")).append(": ").append(c[1]).append("\n");
            else if (c[0].startsWith("Apa yang dimaksud")) terms.append("- **").append(c[0].replace("Apa yang dimaksud dengan ", "").replace("?", "")).append("**: ").append(c[1]).append("\n");
        }
        if (formulas.length() > 0) md.append("## Rumus\n").append(formulas).append("\n");
        if (terms.length() > 0) md.append("## Istilah\n").append(terms).append("\n");
        StringBuilder weak = new StringBuilder();
        for (JSONObject c : Study.of("flashcards", courseId)) {
            boolean hard = J.str(c, "last_rating").equals("again") || J.str(c, "last_rating").equals("hard") || J.dec(c, "ease_factor", 2.5) < 2.25;
            if (hard && weak.length() < 4000) weak.append("- ").append(J.str(c, "front")).append(" → ").append(J.str(c, "back")).append("\n");
        }
        if (weak.length() > 0) md.append("## Kartu yang sering salah\n").append(weak);
        if (md.length() == 0) md.append("Belum ada bahan. Tulis rumus dengan `$$...$$` dan definisi dengan `**istilah**: arti` di catatan.");
        body.addView(Md.view(md.toString(), 15));
        page.addView(Ui.scroll(body), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }
}
