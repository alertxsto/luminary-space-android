package com.example.luminaryspace.ui;

import android.app.DatePickerDialog;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class SummaryPane extends Screen {
    private final CourseScreen host;
    private LinearLayout list, out;
    private static final String[] DAYS = {"Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"};
    private static final String[] STATUS = {"todo", "learning", "mastered"};
    private static final String[] STATUS_NAMES = {"Belum", "Belajar", "Paham"};

    SummaryPane(CourseScreen host) {
        this.host = host;
    }

    @Override
    protected View create() {
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 24);
        return Ui.scroll(list);
    }

    @Override
    protected void onShow() {
        String id = host.courseId;
        list.removeAllViews();
        JSONObject course = Db.get("courses", id);
        if (course == null) return;

        LinearLayout stats = Ui.row();
        out = list;
        stats.addView(stat(String.valueOf(Study.of("materials", id).size()), "materi"), Ui.margin(Ui.weight(1), 0, 0, 4, 0));
        stats.addView(stat(String.valueOf(Study.dueCards(id)), "diulang"), Ui.margin(Ui.weight(1), 4, 0, 4, 0));
        stats.addView(stat(String.valueOf(Study.of("quiz_sets", id).size()), "kuis"), Ui.margin(Ui.weight(1), 4, 0, 0, 0));
        list.addView(stats, Ui.fill());
        if (!J.str(course, "description").isEmpty()) {
            list.addView(Ui.space(10));
            list.addView(Ui.body(J.str(course, "description")));
        }

        header("Peta topik", "Tambah", () -> Ui.ask("Topik baru", "Judul topik", "", t -> {
            if (!t.isEmpty()) {
                Study.addTopic(id, J.obj("title", t));
                onShow();
            }
        }));
        List<JSONObject> topics = Study.roadmap(id);
        if (topics.isEmpty()) out.addView(Ui.small("Belum ada topik. Minta Study Agent menyusunnya dari silabus."));
        for (JSONObject t : topics) {
            LinearLayout row = Ui.row();
            Ui.pad(row, 0, 4, 8, 4);
            int at = java.util.Arrays.asList(STATUS).indexOf(J.str(t, "status"));
            TextView status = Ui.chip(STATUS_NAMES[Math.max(0, at)], at == 2, v -> {
                Db.patch("roadmap_items", J.str(t, "id"), "status", STATUS[(Math.max(0, at) + 1) % 3], "updated_at", Study.now());
                onShow();
            });
            row.addView(status, Ui.margin(Ui.lp(-2, -2), 0, 0, 10, 0));
            LinearLayout text = Ui.col();
            text.addView(Ui.text(J.str(t, "title"), 14.5f, Ui.ink));
            if (!J.str(t, "material_id").isEmpty() && t.optInt("page_start") > 0)
                text.addView(Ui.small("Materi hal. " + t.optInt("page_start")));
            row.addView(text, Ui.weight(1));
            if (!J.str(t, "material_id").isEmpty())
                row.setOnClickListener(v -> act.push(new ReaderScreen(J.str(t, "material_id"), Math.max(1, t.optInt("page_start")))));
            row.setOnLongClickListener(v -> {
                Ui.confirm("Hapus topik ini?", () -> {
                    Db.delete("roadmap_items", J.str(t, "id"));
                    onShow();
                });
                return true;
            });
            out.addView(row, Ui.fill());
        }

        header("Tenggat", "Tambah", () -> addDeadline(id));
        List<JSONObject> deadlines = Study.deadlines(id);
        if (deadlines.isEmpty()) out.addView(Ui.small("Belum ada tenggat."));
        for (JSONObject d : deadlines) {
            boolean done = d.optInt("done") != 0;
            LinearLayout row = Ui.row();
            Ui.pad(row, 0, 4, 8, 4);
            android.widget.CheckBox check = new com.google.android.material.checkbox.MaterialCheckBox(act);
            check.setChecked(done);
            check.setOnClickListener(v -> {
                Db.patch("deadlines", J.str(d, "id"), "done", done ? 0 : 1);
                onShow();
            });
            row.addView(check);
            LinearLayout text = Ui.col();
            TextView title = Ui.text(J.str(d, "title"), 14.5f, done ? Ui.muted : Ui.ink);
            if (done) title.setPaintFlags(title.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            text.addView(title);
            text.addView(Ui.small(J.str(d, "kind").toUpperCase(Locale.ROOT) + " · " + J.str(d, "due_date")));
            row.addView(text, Ui.weight(1));
            row.setOnLongClickListener(v -> {
                Ui.confirm("Hapus tenggat ini?", () -> {
                    Db.delete("deadlines", J.str(d, "id"));
                    onShow();
                });
                return true;
            });
            out.addView(row, Ui.fill());
        }

        header("Jadwal kuliah", "Tambah", () -> addSchedule(id));
        List<JSONObject> schedules = Study.sort(Study.of("course_schedules", id), s -> s.optInt("day_of_week") * 10000 + Integer.parseInt(J.str(s, "start_time", "0000").replace(":", "")), false);
        if (schedules.isEmpty()) out.addView(Ui.small("Belum ada jadwal."));
        for (JSONObject s : schedules) {
            TextView t = Ui.text(DAYS[Math.max(0, Math.min(6, s.optInt("day_of_week") - 1))] + "  " + J.str(s, "start_time") + "-" + J.str(s, "end_time")
                    + (J.str(s, "room").isEmpty() ? "" : "  ·  " + J.str(s, "room")), 14.5f, Ui.ink);
            Ui.pad(t, 0, 6, 0, 6);
            t.setOnLongClickListener(v -> {
                Ui.confirm("Hapus jadwal ini?", () -> {
                    Db.delete("course_schedules", J.str(s, "id"));
                    onShow();
                });
                return true;
            });
            out.addView(t, Ui.fill());
        }

        header("Nilai", "Tambah", () -> grade(id, null));
        List<JSONObject> grades = Study.of("grade_components", id);
        double weighted = 0, weights = 0;
        for (JSONObject g : grades) {
            LinearLayout row = Ui.row();
            Ui.pad(row, 0, 4, 8, 4);
            row.addView(Ui.text(J.str(g, "name"), 14.5f, Ui.ink), Ui.weight(1));
            boolean scored = g.has("score") && !g.isNull("score");
            row.addView(Ui.small((int) g.optDouble("weight_pct") + "%  ·  " + (scored ? (int) g.optDouble("score") : "-")));
            if (scored) {
                weighted += g.optDouble("score") * g.optDouble("weight_pct");
                weights += g.optDouble("weight_pct");
            }
            row.setOnClickListener(v -> grade(id, g));
            out.addView(row, Ui.fill());
        }
        if (weights > 0) out.addView(Ui.small(String.format(Locale.US, "Nilai sementara: %.1f dari komponen yang sudah ada skor (bobot %d%%)", weighted / weights, (int) weights)));

        header("Rencana belajar", "Susun otomatis", () -> {
            int n = Study.generatePlan(id);
            Ui.toast(n + " tugas disusun.");
            onShow();
        });
        List<JSONObject> tasks = Study.sort(Study.of("study_plan_tasks", id), t -> (t.optInt("done") == 0 ? "0" : "1") + t.optString("day_date") + String.format(Locale.US, "%014d", t.optLong("created_at")), false);
        if (tasks.isEmpty()) out.addView(Ui.small("Belum ada rencana."));
        for (JSONObject t : tasks) {
            boolean done = t.optInt("done") != 0;
            LinearLayout row = Ui.row();
            Ui.pad(row, 0, 4, 8, 4);
            android.widget.CheckBox check = new com.google.android.material.checkbox.MaterialCheckBox(act);
            check.setChecked(done);
            check.setOnClickListener(v -> {
                Db.patch("study_plan_tasks", J.str(t, "id"), "done", done ? 0 : 1);
                onShow();
            });
            row.addView(check);
            LinearLayout text = Ui.col();
            text.addView(Ui.text(J.str(t, "title"), 14.5f, done ? Ui.muted : Ui.ink));
            text.addView(Ui.small(J.str(t, "day_date")));
            row.addView(text, Ui.weight(1));
            out.addView(row, Ui.fill());
        }
    }

    private View stat(String value, String label) {
        LinearLayout c = Ui.card();
        c.addView(Ui.title(value));
        c.addView(Ui.small(label));
        return c;
    }

    private void header(String title, String action, Runnable run) {
        out = Ui.card();
        Ui.pad(out, 16, 8, 8, 10);
        list.addView(out, Ui.margin(Ui.fill(), 0, 12, 0, 0));
        LinearLayout head = Ui.row();
        head.addView(Ui.heading(title), Ui.weight(1));
        head.addView(Ui.flat(action, v -> run.run()));
        out.addView(head, Ui.fill());
    }

    private void addDeadline(String courseId) {
        LinearLayout form = Ui.col();
        EditText title = Ui.input("Judul", "");
        form.addView(title, Ui.fill());
        form.addView(Ui.space(10));
        String[] kind = {"tugas"};
        String[] date = {Study.today()};
        LinearLayout kinds = Ui.row();
        for (String k : Study.KINDS)
            kinds.addView(Ui.chip(k.toUpperCase(Locale.ROOT), k.equals(kind[0]), v -> {
                kind[0] = k;
                for (int i = 0; i < kinds.getChildCount(); i++) {
                    TextView c = (TextView) kinds.getChildAt(i);
                    boolean on = Study.KINDS[i].equals(k);
                    c.setTextColor(on ? Ui.hiOn : Ui.ink2);
                    c.setBackground(on ? Ui.box(Ui.hi, 0, 99) : Ui.box(0, Ui.border, 99));
                }
            }), Ui.margin(Ui.lp(-2, -2), 0, 0, 6, 0));
        form.addView(Ui.hscroll(kinds));
        form.addView(Ui.space(10));
        TextView pick = Ui.ghost(date[0], null);
        pick.setOnClickListener(v -> {
            Calendar now = Calendar.getInstance();
            new DatePickerDialog(act, (p, y, m, d) -> {
                date[0] = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
                pick.setText(date[0]);
            }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show();
        });
        form.addView(pick, Ui.fill());
        Ui.form("Tenggat baru", form, "Simpan", () -> {
            if (title.getText().toString().trim().isEmpty()) return;
            Study.addDeadline(courseId, title.getText().toString().trim(), kind[0], date[0], "");
            onShow();
        });
    }

    private void addSchedule(String courseId) {
        LinearLayout form = Ui.col();
        int[] day = {1};
        TextView dayPick = Ui.ghost(DAYS[0], null);
        dayPick.setOnClickListener(v -> Ui.menu(DAYS, which -> {
            day[0] = which + 1;
            dayPick.setText(DAYS[which]);
        }));
        EditText start = Ui.input("Mulai (08:00)", "08:00");
        EditText end = Ui.input("Selesai (10:00)", "10:00");
        EditText room = Ui.input("Ruang", "");
        form.addView(dayPick, Ui.fill());
        form.addView(Ui.space(8));
        form.addView(start, Ui.fill());
        form.addView(Ui.space(8));
        form.addView(end, Ui.fill());
        form.addView(Ui.space(8));
        form.addView(room, Ui.fill());
        Ui.form("Jadwal kuliah", form, "Simpan", () -> {
            String a = start.getText().toString().trim(), b = end.getText().toString().trim();
            if (!a.matches("\\d\\d:\\d\\d") || !b.matches("\\d\\d:\\d\\d")) {
                Ui.toast("Format jam harus HH:MM, contoh 08:00.");
                return;
            }
            Db.put("course_schedules", J.obj("id", Db.id("sch"), "course_id", courseId, "day_of_week", day[0], "start_time", a, "end_time", b,
                    "room", room.getText().toString().trim(), "created_at", Study.now()));
            onShow();
        });
    }

    private void grade(String courseId, JSONObject existing) {
        LinearLayout form = Ui.col();
        EditText name = Ui.input("Komponen (UTS, Tugas, ...)", existing == null ? "" : J.str(existing, "name"));
        EditText weight = Ui.input("Bobot (%)", existing == null ? "" : String.valueOf((int) existing.optDouble("weight_pct")));
        boolean scored = existing != null && existing.has("score") && !existing.isNull("score");
        EditText score = Ui.input("Nilai (0-100, kosongkan jika belum ada)", scored ? String.valueOf((int) existing.optDouble("score")) : "");
        weight.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        score.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(name, Ui.fill());
        form.addView(Ui.space(8));
        form.addView(weight, Ui.fill());
        form.addView(Ui.space(8));
        form.addView(score, Ui.fill());
        if (existing != null) {
            form.addView(Ui.space(8));
            form.addView(Ui.danger("Hapus komponen", v -> {
                Db.delete("grade_components", J.str(existing, "id"));
                onShow();
            }), Ui.fill());
        }
        Ui.form("Komponen nilai", form, "Simpan", () -> {
            if (name.getText().toString().trim().isEmpty()) return;
            double w = number(weight.getText().toString(), 0);
            Object s = score.getText().toString().trim().isEmpty() ? null : (Object) Math.max(0, Math.min(100, number(score.getText().toString(), 0)));
            JSONObject row = existing == null ? J.obj("id", Db.id("grd"), "course_id", courseId, "created_at", Study.now()) : existing;
            J.put(row, "name", name.getText().toString().trim());
            J.put(row, "weight_pct", Math.max(0, Math.min(100, w)));
            J.put(row, "score", s);
            Db.put("grade_components", row);
            onShow();
        });
    }

    private static double number(String text, double fallback) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
