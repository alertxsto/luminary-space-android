package com.example.luminaryspace.ui;

import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

public class CourseFormScreen extends Screen {
    private final String id;
    private String color;

    public CourseFormScreen(String id) {
        this.id = id;
    }

    @Override
    protected View create() {
        JSONObject c = id == null ? new JSONObject() : Db.get("courses", id);
        color = J.str(c, "color", Study.COLORS[0]);
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar(id == null ? "Mata kuliah baru" : "Ubah mata kuliah", () -> act.pop()));
        LinearLayout form = Ui.col();
        Ui.pad(form, 16, 4, 16, 24);

        EditText name = field(form, "Nama mata kuliah", J.str(c, "name"));
        EditText code = field(form, "Kode", J.str(c, "code"));
        EditText semester = field(form, "Semester", J.str(c, "semester"));
        EditText lecturer = field(form, "Dosen", J.str(c, "lecturer"));
        EditText credits = field(form, "SKS", c.has("credits") ? String.valueOf(c.optInt("credits")) : "3");
        credits.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText description = Ui.area("Deskripsi", J.str(c, "description"), 2);
        form.addView(Ui.space(12));
        form.addView(description, Ui.fill());
        EditText syllabus = Ui.area("Silabus atau RPS (tempel di sini)", J.str(c, "syllabus"), 5);
        form.addView(Ui.space(12));
        form.addView(syllabus, Ui.fill());

        label(form, "Warna");
        LinearLayout colors = Ui.row();
        for (String hex : Study.COLORS) {
            View dot = Ui.dot(Ui.color(hex, 0), 30);
            dot.setBackground(Ui.box(Ui.color(hex, 0), hex.equals(color) ? Ui.ink : 0, 15));
            dot.setOnClickListener(v -> {
                color = hex;
                for (int i = 0; i < colors.getChildCount(); i++) colors.getChildAt(i).setBackground(Ui.box(Ui.color(Study.COLORS[i], 0), 0, 15));
                dot.setBackground(Ui.box(Ui.color(hex, 0), Ui.ink, 15));
            });
            colors.addView(dot);
        }
        form.addView(Ui.hscroll(colors));
        form.addView(Ui.space(18));
        form.addView(Ui.button("Simpan", v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                Ui.toast("Nama mata kuliah wajib diisi.");
                return;
            }
            int sks;
            try {
                sks = Math.max(1, Math.min(12, Integer.parseInt(credits.getText().toString().trim())));
            } catch (NumberFormatException e) {
                sks = 3;
            }
            JSONObject fields = J.obj("name", n, "code", code.getText().toString().trim(), "semester", semester.getText().toString().trim(),
                    "lecturer", lecturer.getText().toString().trim(), "description", description.getText().toString().trim(),
                    "syllabus", syllabus.getText().toString(), "color", color, "credits", sks);
            JSONObject saved = Study.saveCourse(id, fields);
            act.pop();
            if (id == null) act.push(new CourseScreen(J.str(saved, "id"), 0));
        }), Ui.fill());
        page.addView(Ui.scroll(form), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    private void label(LinearLayout form, String text) {
        form.addView(Ui.space(12));
        form.addView(Ui.small(text));
        form.addView(Ui.space(4));
    }

    private EditText field(LinearLayout form, String label, String value) {
        form.addView(Ui.space(12));
        EditText e = Ui.input(label, value);
        form.addView(e, Ui.fill());
        return e;
    }
}
