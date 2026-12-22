package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.List;

public class NotesPane extends Screen {
    private final CourseScreen host;
    private LinearLayout list;

    NotesPane(CourseScreen host) {
        this.host = host;
    }

    @Override
    protected View create() {
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 96);
        return Ui.withFab(Ui.scroll(list), "Catatan", com.example.luminaryspace.R.drawable.ic_add, v -> act.push(new NoteScreen(null, host.courseId)));
    }

    @Override
    protected void onShow() {
        list.removeAllViews();
        List<JSONObject> notes = Study.notes(host.courseId);
        if (notes.isEmpty()) list.addView(Ui.empty(com.example.luminaryspace.R.drawable.ic_edit, "Belum ada catatan", "Tulis sendiri atau simpan jawaban Study Agent sebagai catatan."), Ui.fill());
        for (JSONObject n : notes) {
            LinearLayout card = Ui.tappable(Ui.card(), v -> act.push(new NoteScreen(J.str(n, "id"), host.courseId)));
            LinearLayout head = Ui.row();
            head.addView(Ui.heading(J.str(n, "title")), Ui.weight(1));
            if (n.optInt("pinned") != 0) head.addView(Ui.badge("Disematkan", Ui.hiInk));
            card.addView(head);
            String content = J.str(n, "content").replaceAll("[#*`>]", "").replace("\n", " ").trim();
            if (!content.isEmpty()) {
                TextView preview = Ui.body(content.substring(0, Math.min(160, content.length())));
                preview.setMaxLines(2);
                preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(preview);
            }
            list.addView(card, Ui.margin(Ui.fill(), 0, 0, 0, 8));
        }
    }
}
