package com.example.luminaryspace.ui;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

public class HomeScreen extends Screen {
    private LinearLayout list;
    private static long endAt;
    private static int minutes = 25;
    private static String focusCourse = "";
    private static boolean running;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            long left = endAt - System.currentTimeMillis();
            if (left <= 0) {
                running = false;
                Study.logStudy(focusCourse.isEmpty() ? null : focusCourse, minutes, "pomodoro");
                Ui.toast("Sesi fokus " + minutes + " menit selesai.");
                onShow();
                return;
            }
            if (clock != null) clock.setText(String.format(Locale.US, "%02d:%02d", left / 60000, left / 1000 % 60));
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected boolean tab() {
        return true;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar("Beranda", null, Ui.iconButton("⌕", v -> act.push(new SearchScreen(null)))));
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 20);
        page.addView(Ui.scroll(list), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    @Override
    protected void onHide() {
        handler.removeCallbacks(tick);
    }

    @Override
    protected void onShow() {
        list.removeAllViews();
        list.addView(Ui.text("Halo, " + Db.username(), 28, Ui.ink));
        int streak = Study.streakDays();
        list.addView(Ui.body(streak > 0 ? "Sudah " + streak + " hari berturut-turut belajar." : "Belum ada aktivitas hari ini."));
        list.addView(Ui.space(14));

        JSONObject focus = Study.focus();
        if (focus != null) {
            LinearLayout card = Ui.card();
            card.setBackground(Ui.box(Ui.pc, 0, 24));
            Ui.pad(card, 20, 18, 20, 18);
            TextView kicker = Ui.text("Fokus berikutnya", 12.5f, Ui.onPc);
            card.addView(kicker);
            card.addView(Ui.space(4));
            TextView head = Ui.text(J.str(focus, "title"), 20, Ui.onPc);
            card.addView(head);
            TextView why = Ui.text(J.str(focus, "reason"), 14, Ui.onPc);
            card.addView(why);
            card.addView(Ui.space(14));
            LinearLayout go = Ui.row();
            go.addView(Ui.button("Mulai", v -> openFocus(focus)));
            card.addView(go);
            list.addView(card, Ui.fill());
            list.addView(Ui.space(12));
        }

        int due = Study.dueCards(null);
        LinearLayout stats = Ui.row();
        stats.addView(stat(String.valueOf(due), "kartu jatuh tempo", com.example.luminaryspace.R.drawable.ic_layers, v -> act.openTab(2)), Ui.margin(Ui.weight(1), 0, 0, 6, 0));
        stats.addView(stat(String.valueOf(Db.all("courses").size()), "mata kuliah", com.example.luminaryspace.R.drawable.ic_book, v -> act.openTab(1)), Ui.margin(Ui.weight(1), 6, 0, 0, 0));
        list.addView(stats, Ui.fill());
        list.addView(Ui.space(12));

        timerCard();
        list.addView(Ui.space(12));

        List<JSONObject> deadlines = Study.deadlines(null);
        boolean any = false;
        for (JSONObject d : deadlines) {
            JSONObject course = Db.get("courses", J.str(d, "course_id"));
            if (d.optInt("done") != 0 || course == null) continue;
            if (!any) {
                list.addView(Ui.label("Tenggat terdekat"));
                list.addView(Ui.space(8));
                any = true;
            }
            int left = Study.daysUntil(J.str(d, "due_date"));
            String when = left == Integer.MAX_VALUE ? J.str(d, "due_date") : left < 0 ? "lewat " + -left + " hari" : left == 0 ? "hari ini" : left + " hari lagi";
            LinearLayout row = Ui.tappable(Ui.card(), v -> act.push(new CourseScreen(J.str(course, "id"), 0)));
            LinearLayout line = Ui.row();
            line.addView(Ui.leading(com.example.luminaryspace.R.drawable.ic_event, Ui.tint(Ui.color(J.str(course, "color"), Ui.hi), 48), Ui.color(J.str(course, "color"), Ui.hi)));
            LinearLayout text = Ui.col();
            text.addView(Ui.text(J.str(d, "title"), 14.5f, Ui.ink));
            text.addView(Ui.small(J.str(course, "name") + " · " + J.str(d, "kind").toUpperCase(Locale.ROOT)));
            line.addView(text, Ui.weight(1));
            line.addView(Ui.badge(when, left < 0 ? Ui.danger : left <= 2 ? Ui.hiInk : Ui.muted));
            row.addView(line);
            list.addView(row, Ui.margin(Ui.fill(), 0, 0, 0, 8));
            if (list.getChildCount() > 12) break;
        }

        int minutesWeek = 0;
        for (JSONObject l : Db.all("study_time_logs", l -> l.optLong("created_at") > System.currentTimeMillis() - 7 * 86_400_000L))
            minutesWeek += l.optInt("minutes");
        list.addView(Ui.space(6));
        int minutesToday = 0;
        for (JSONObject l : Db.all("study_time_logs", l -> Study.date(l.optLong("created_at")).equals(Study.today())))
            minutesToday += l.optInt("minutes");
        list.addView(Ui.small("Hari ini: " + minutesToday + " dari target " + Study.preferences().optInt("daily_target_min", 60) + " menit"));
        list.addView(Ui.small("Waktu belajar 7 hari terakhir: " + minutesWeek / 60 + " j " + minutesWeek % 60 + " m"));
        if (running) handler.post(tick);
    }

    private View stat(String value, String label, int icon, View.OnClickListener click) {
        LinearLayout c = Ui.stat(value, label, icon);
        c.setOnClickListener(click);
        return c;
    }

    private void openFocus(JSONObject focus) {
        String studio = J.str(focus, "studio"), course = J.str(focus, "course_id");
        if (studio.equals("review")) act.openTab(2);
        else if (course.isEmpty()) act.openTab(1);
        else {
            int tab = studio.equals("materials") ? 1 : studio.equals("agent") ? 2 : studio.equals("practice") ? 4 : 0;
            CourseScreen screen = new CourseScreen(course, tab);
            if (studio.equals("agent")) screen.firstPrompt = J.str(focus, "prompt");
            act.push(screen);
        }
    }

    private void timerCard() {
        LinearLayout card = Ui.card();
        card.addView(Ui.heading("Timer fokus"));
        clock = Ui.text(running ? "" : String.format(Locale.US, "%02d:00", minutes), 48, Ui.ink);
        clock.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        card.addView(clock);
        LinearLayout controls = Ui.row();
        if (!running) {
            for (int m : new int[]{15, 25, 45}) {
                controls.addView(Ui.chip(m + " m", m == minutes, v -> {
                    minutes = m;
                    onShow();
                }), Ui.margin(Ui.lp(-2, -2), 0, 0, 8, 0));
            }
            controls.addView(Ui.chip(focusCourse.isEmpty() ? "Umum" : nameOf(focusCourse), false, v -> chooseCourse()));
        }
        card.addView(Ui.space(8));
        card.addView(controls);
        card.addView(Ui.space(10));
        card.addView(running
                ? Ui.tonal("Berhenti", v -> {
            long done = (System.currentTimeMillis() - (endAt - minutes * 60000L)) / 60000;
            running = false;
            if (done >= 1) Study.logStudy(focusCourse.isEmpty() ? null : focusCourse, (int) done, "pomodoro");
            onShow();
        })
                : Ui.button("Mulai fokus", v -> {
            running = true;
            endAt = System.currentTimeMillis() + minutes * 60000L;
            onShow();
        }), Ui.fill());
        list.addView(card, Ui.fill());
    }

    private String nameOf(String courseId) {
        JSONObject c = Db.get("courses", courseId);
        return c == null ? "Umum" : J.str(c, "name");
    }

    private void chooseCourse() {
        List<JSONObject> courses = Study.courses();
        String[] names = new String[courses.size() + 1];
        names[0] = "Umum";
        for (int i = 0; i < courses.size(); i++) names[i + 1] = J.str(courses.get(i), "name");
        Ui.menu(names, which -> {
            focusCourse = which == 0 ? "" : J.str(courses.get(which - 1), "id");
            onShow();
        });
    }
}
