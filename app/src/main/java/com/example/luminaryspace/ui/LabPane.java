package com.example.luminaryspace.ui;

import android.graphics.Typeface;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.CodeRunner;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

public class LabPane extends Screen {
    private final CourseScreen host;
    private String lang = "javascript";
    private EditText code, stdin;
    private TextView output;

    LabPane(CourseScreen host) {
        this.host = host;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        Ui.pad(page, 16, 4, 16, 16);
        LinearLayout langs = Ui.row();
        String[][] options = {{"javascript", "JavaScript"}, {"sql", "SQL"}};
        for (String[] o : options)
            langs.addView(Ui.chip(o[1], lang.equals(o[0]), v -> {
                lang = o[0];
                view = null;
                host.showPane();
            }), Ui.margin(Ui.lp(-2, -2), 0, 0, 8, 0));
        page.addView(langs);
        page.addView(Ui.space(10));
        if (lang.equals("python")) {
            page.addView(Ui.body("Python belum bisa dijalankan di aplikasi ini. Pakai JavaScript atau SQL untuk latihan kode."));
            return Ui.scroll(page);
        }
        code = Ui.area("Tulis kode di sini", lang.equals("sql")
                ? "CREATE TABLE mhs (nama TEXT, ipk REAL);\nINSERT INTO mhs VALUES ('Ani', 3.8), ('Budi', 3.4);\nSELECT * FROM mhs ORDER BY ipk DESC;"
                : "console.log('halo');", 10);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextSize(13);
        page.addView(code, Ui.fill());
        if (lang.equals("javascript")) {
            stdin = Ui.area("Input (satu baris per input())", "", 2);
            page.addView(Ui.space(8));
            page.addView(stdin, Ui.fill());
        }
        page.addView(Ui.space(10));
        output = Ui.text("", 13, Ui.ink);
        output.setTypeface(Typeface.MONOSPACE);
        Ui.pad(output, 12, 10, 12, 10);
        output.setBackground(Ui.box(Ui.recessed, Ui.border, 10));
        output.setTextIsSelectable(true);
        page.addView(Ui.button("Jalankan", v -> {
            String source = code.getText().toString(), input = stdin == null ? "" : stdin.getText().toString();
            output.setText("Menjalankan...");
            Bg.run(() -> lang.equals("sql") ? CodeRunner.sql(source) : CodeRunner.javascript(source, input), r -> show(output, r));
        }), Ui.fill());
        page.addView(Ui.space(10));
        page.addView(output, Ui.fill());
        return Ui.scroll(page);
    }

    static void show(TextView target, CodeRunner.Result r) {
        String text = r.out.toString() + (r.err.length() > 0 ? r.err.toString() : "");
        target.setText(text.isEmpty() ? "(tidak ada output)" : text.trim());
        target.setTextColor(r.ok() ? Ui.ink : Ui.danger);
    }

    static View exercise(JSONObject widget) {
        LinearLayout box = Ui.card();
        box.addView(Ui.heading(J.str(widget, "title")));
        box.addView(Md.view(J.str(widget, "task"), 14));
        String lang = J.str(widget, "lang");
        if (lang.equals("python")) {
            box.addView(Ui.space(8));
            box.addView(Ui.small("Python belum bisa dijalankan di aplikasi ini. Kerjakan di tempat lain, lalu tempel jawabannya ke chat."));
            return box;
        }
        EditText code = Ui.area("Kode", J.str(widget, "starterCode"), 6);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextSize(13);
        box.addView(Ui.space(8));
        box.addView(code, Ui.fill());
        TextView result = Ui.text("", 13, Ui.ink);
        result.setTypeface(Typeface.MONOSPACE);
        box.addView(Ui.space(8));
        box.addView(Ui.button("Jalankan & periksa", v -> {
            String source = code.getText().toString();
            List<JSONObject> tests = J.list(widget, "tests");
            result.setText("Menjalankan...");
            Bg.run(() -> {
                if (lang.equals("sql") || tests.isEmpty()) return new Object[]{lang.equals("sql") ? CodeRunner.sql(source) : CodeRunner.javascript(source, ""), null};
                StringBuilder report = new StringBuilder();
                int passed = 0;
                for (int i = 0; i < tests.size(); i++) {
                    CodeRunner.Result r = CodeRunner.javascript(source, J.str(tests.get(i), "stdin"));
                    boolean ok = r.ok() && CodeRunner.normalize(r.out.toString()).equals(CodeRunner.normalize(J.str(tests.get(i), "expected")));
                    if (ok) passed++;
                    else report.append(String.format(Locale.US, "Tes %d gagal\n  diharapkan: %s\n  hasil: %s\n", i + 1, J.str(tests.get(i), "expected"), (r.out.toString() + r.err).trim()));
                }
                return new Object[]{null, passed + "/" + tests.size() + " tes lolos\n" + report};
            }, r -> {
                Object[] pair = (Object[]) r;
                if (pair[0] != null) show(result, (CodeRunner.Result) pair[0]);
                else {
                    result.setText(((String) pair[1]).trim());
                    result.setTextColor(((String) pair[1]).startsWith(tests(widget) + "/" + tests(widget)) ? Ui.ok : Ui.danger);
                }
            });
        }), Ui.fill());
        box.addView(result);
        return box;
    }

    private static int tests(JSONObject widget) {
        return J.list(widget, "tests").size();
    }
}
