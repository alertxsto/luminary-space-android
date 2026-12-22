package com.example.luminaryspace.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CardsScreen extends Screen {
    private final String heading;
    private final List<String> queue;
    private final int total;
    private boolean revealed;
    private int again, good, requeued;
    private final java.util.Map<String, Integer> repeats = new java.util.HashMap<>();
    private LinearLayout stage;
    private com.google.android.material.progressindicator.LinearProgressIndicator progress;
    private final long started = System.currentTimeMillis();
    private final boolean cram;

    public CardsScreen(String heading, List<String> ids) {
        this(heading, ids, false);
    }

    public CardsScreen(String heading, List<String> ids, boolean cram) {
        this.heading = heading;
        this.queue = new ArrayList<>(ids);
        if (cram) Collections.shuffle(queue);
        this.total = ids.size();
        this.cram = cram;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar(heading, () -> act.pop()));
        progress = new com.google.android.material.progressindicator.LinearProgressIndicator(act);
        progress.setMax(Math.max(1, total));
        page.addView(progress, new LinearLayout.LayoutParams(-1, -2));
        stage = Ui.col();
        Ui.pad(stage, 16, 8, 16, 16);
        page.addView(Ui.scroll(stage), new LinearLayout.LayoutParams(-1, 0, 1));
        draw();
        return page;
    }

    private void draw() {
        stage.removeAllViews();
        JSONObject card = queue.isEmpty() ? null : Db.get("flashcards", queue.get(0));
        while (card == null && !queue.isEmpty()) {
            queue.remove(0);
            card = queue.isEmpty() ? null : Db.get("flashcards", queue.get(0));
        }
        progress.setProgressCompat(total - queue.size(), true);
        if (card == null) {
            int minutes = (int) Math.max(1, (System.currentTimeMillis() - started) / 60000);
            if (total > 0) Study.logStudy(null, minutes, "manual");
            LinearLayout box = Ui.col();
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            Ui.pad(box, 8, 48, 8, 0);
            box.addView(Ui.leading(com.example.luminaryspace.R.drawable.ic_check), Ui.margin(Ui.lp(Ui.dp(40), Ui.dp(40)), 0, 0, 0, 14));
            TextView done = Ui.text("Sesi selesai", 24, Ui.ink);
            done.setGravity(Gravity.CENTER);
            box.addView(done, Ui.fill());
            TextView stats = Ui.body(total + " kartu ditinjau, " + again + " kali diulang, " + good + " lancar.");
            stats.setGravity(Gravity.CENTER);
            box.addView(stats, Ui.margin(Ui.fill(), 0, 6, 0, 0));
            box.addView(Ui.space(24));
            box.addView(Ui.button("Selesai", v -> act.pop()), Ui.lp(-1, Ui.dp(52)));
            stage.addView(box, Ui.fill());
            return;
        }
        JSONObject current = card;
        String front = J.str(current, "front"), back = J.str(current, "back");
        boolean cloze = Cloze.is(front);
        TextView remaining = Ui.small((total - queue.size() + 1) + " dari " + total + (cram ? "  ·  mode kebut" : ""));
        stage.addView(remaining);
        stage.addView(Ui.space(10));
        LinearLayout face = Ui.card();
        face.setBackground(Ui.box(revealed ? Ui.sc : Ui.pc, 0, 28));
        Ui.pad(face, 22, 28, 22, 28);
        face.setMinimumHeight(Ui.dp(220));
        face.setGravity(Gravity.CENTER_VERTICAL);
        TextView question = Md.passive(cloze ? (revealed ? Cloze.filled(front) : Cloze.masked(front)) : front, 20);
        question.setTextColor(revealed ? Ui.onSc : Ui.onPc);
        face.addView(question);
        if (!J.str(current, "hint").isEmpty() && !revealed) {
            face.addView(Ui.space(10));
            face.addView(Ui.text("Petunjuk: " + J.str(current, "hint"), 13, Ui.onPc));
        }
        if (revealed && !back.isEmpty()) {
            face.addView(Ui.space(14));
            View line = Ui.divider();
            line.setBackgroundColor(Ui.tint(Ui.onSc, 60));
            face.addView(line);
            face.addView(Ui.space(14));
            TextView answer = Md.passive(back, 17);
            answer.setTextColor(Ui.onSc);
            face.addView(answer);
        }
        if (!revealed) face.setOnClickListener(v -> {
            revealed = true;
            draw();
        });
        stage.addView(face, Ui.fill());
        stage.addView(Ui.space(16));
        if (!revealed) {
            stage.addView(Ui.button("Tampilkan jawaban", v -> {
                revealed = true;
                draw();
            }), Ui.lp(-1, Ui.dp(52)));
            return;
        }
        LinearLayout buttons = Ui.row();
        String[] ratings = {"again", "hard", "good", "easy"};
        String[] names = {"Lupa", "Sulit", "Bisa", "Mudah"};
        for (int i = 0; i < 4; i++) {
            String rating = ratings[i];
            String label = names[i] + (cram ? "" : "\n" + Study.intervalLabel(current, rating));
            TextView b = rating.equals("good") ? Ui.button(label, v -> rate(current, rating)) : Ui.tonal(label, v -> rate(current, rating));
            b.setTextSize(13);
            b.setMinHeight(Ui.dp(60));
            b.setMinimumHeight(Ui.dp(60));
            ((com.google.android.material.button.MaterialButton) b).setInsetTop(0);
            ((com.google.android.material.button.MaterialButton) b).setInsetBottom(0);
            ((com.google.android.material.button.MaterialButton) b).setCornerRadius(Ui.dp(16));
            b.setPadding(0, 0, 0, 0);
            buttons.addView(b, Ui.margin(Ui.weight(1), 3, 0, 3, 0));
        }
        stage.addView(buttons, Ui.fill());
    }

    private void rate(JSONObject card, String rating) {
        String id = J.str(card, "id");
        if (!cram) Study.review(id, rating);
        queue.remove(0);
        if (rating.equals("again")) {
            again++;
            int count = repeats.getOrDefault(id, 0);
            if (count < 2) {
                repeats.put(id, count + 1);
                queue.add(Math.min(queue.size(), 3), id);
            }
        } else good++;
        revealed = false;
        draw();
    }
}
