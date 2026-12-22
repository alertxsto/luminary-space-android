package com.example.luminaryspace.ui;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.App;
import com.example.luminaryspace.ai.Providers;
import com.example.luminaryspace.data.Blobs;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class SettingsScreen extends Screen {
    private LinearLayout list;

    @Override
    protected boolean tab() {
        return true;
    }

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar("Setelan", null));
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 24);
        page.addView(Ui.scroll(list), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    private LinearLayout section(String title) {
        list.addView(Ui.space(10));
        TextView head = Ui.label(title);
        Ui.pad(head, 16, 12, 16, 6);
        list.addView(head, Ui.fill());
        LinearLayout group = Ui.col();
        list.addView(group, Ui.fill());
        return group;
    }

    private void line(LinearLayout group, String label, String value, View.OnClickListener click) {
        LinearLayout row = Ui.col();
        Ui.pad(row, 16, 12, 16, 12);
        if (click != null) row.setBackground(Ui.press());
        row.addView(Ui.text(label, 16, Ui.ink));
        if (value != null && !value.isEmpty()) row.addView(Ui.text(value, 13.5f, Ui.muted));
        if (click != null) row.setOnClickListener(click);
        group.addView(row, Ui.fill());
    }

    @Override
    protected void onShow() {
        list.removeAllViews();
        LinearLayout account = section("Akun");
        line(account, "Nama pengguna", Db.username(), null);
        JSONObject me = Study.preferences();
        line(account, "Program studi", J.str(me, "study_program", "Belum diisi"), v -> Ui.menu(AuthActivity.PROGRAMS, which -> {
            Db.put("prefs", J.put(Study.preferences(), "study_program", AuthActivity.PROGRAMS[which]));
            onShow();
        }));
        int[] targets = {30, 60, 90, 120, 180, 240};
        String[] targetLabels = new String[targets.length];
        for (int i = 0; i < targets.length; i++) targetLabels[i] = targets[i] + " menit";
        line(account, "Target belajar per hari", me.optInt("daily_target_min", 60) + " menit", v -> Ui.menu(targetLabels, which -> {
            Db.put("prefs", J.put(Study.preferences(), "daily_target_min", targets[which]));
            onShow();
        }));
        line(account, "Penyimpanan", Db.cloud() ? "Firebase" : "Di perangkat ini", null);
        line(account, "Keluar", "Keluar dari akun ini", v -> Ui.confirm("Keluar dari akun ini?", () -> act.signedOut()));

        LinearLayout look = section("Tampilan");
        String mode = act.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("theme", "system");
        String[][] modes = {{"system", "Ikuti sistem"}, {"light", "Terang"}, {"dark", "Gelap"}};
        String current = "Ikuti sistem";
        for (String[] m : modes) if (m[0].equals(mode)) current = m[1];
        line(look, "Tema", current, v -> Ui.menu(new String[]{modes[0][1], modes[1][1], modes[2][1]}, which -> {
            act.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("theme", modes[which][0]).apply();
            App.applyTheme();
            onShow();
        }));
        LinearLayout dynamic = Ui.row();
        Ui.pad(dynamic, 16, 8, 16, 8);
        LinearLayout dynamicText = Ui.col();
        dynamicText.addView(Ui.text("Warna dinamis", 16, Ui.ink));
        dynamicText.addView(Ui.text("Ikuti warna wallpaper (Android 12 ke atas)", 13.5f, Ui.muted));
        dynamic.addView(dynamicText, Ui.weight(1));
        com.google.android.material.materialswitch.MaterialSwitch toggle = new com.google.android.material.materialswitch.MaterialSwitch(act);
        toggle.setChecked(act.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("dynamic", true));
        toggle.setOnCheckedChangeListener((b, on) -> {
            act.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("dynamic", on).apply();
            Ui.toast("Tutup lalu buka lagi aplikasinya untuk menerapkan warna.");
        });
        dynamic.addView(toggle);
        look.addView(dynamic, Ui.fill());

        LinearLayout ai = section("Model AI");
        JSONObject prefs = Study.preferences();
        String model = J.str(prefs, "default_model_id");
        line(ai, "Model bawaan", model.isEmpty() ? "Belum dipilih" : model, v -> Pickers.model((p, m) -> {
            Db.put("prefs", J.put(J.put(Study.preferences(), "default_model_provider", p), "default_model_id", m));
            onShow();
        }));
        line(ai, "Tingkat berpikir", Pickers.levelName(J.str(prefs, "default_thinking_level", "low")), v -> Pickers.thinking(level -> {
            Db.put("prefs", J.put(Study.preferences(), "default_thinking_level", level));
            onShow();
        }));
        for (JSONObject p : Providers.list()) {
            LinearLayout row = Ui.row();
            Ui.pad(row, 16, 12, 16, 12);
            row.setBackground(Ui.press());
            row.addView(Ui.text(J.str(p, "name"), 16, Ui.ink), Ui.weight(1));
            row.addView(Ui.badge(Providers.ready(p) ? "Aktif" : J.str(p, "api_key").isEmpty() ? "Belum ada key" : "Mati", Providers.ready(p) ? Ui.ok : Ui.muted));
            row.setOnClickListener(v -> act.push(new ProviderScreen(J.str(p, "id"))));
            ai.addView(row, Ui.fill());
        }
        line(ai, "Tambah provider sendiri", Db.cloud() ? "API key tersimpan di data akunmu di Firebase" : "Endpoint yang kompatibel dengan OpenAI", v -> act.push(new ProviderScreen(null)));

        LinearLayout data = section("Data");
        line(data, "Ekspor cadangan", "Simpan semua data sebagai file .json", v -> act.create("luminary-cadangan-" + Study.today() + ".json", "application/json", uri -> write(uri, Study.backup())));
        line(data, "Impor cadangan", "Pulihkan dari file .json", v -> act.pick(new String[]{"application/json", "text/plain", "*/*"}, uris -> {
            Bg.run(() -> Study.restore(read(uris.get(0))), count -> {
                Ui.toast(count + " mata kuliah diimpor.");
                onShow();
            });
        }));
        line(data, "Ekspor jadwal dan tenggat", "File kalender .ics", v -> act.create("luminary-jadwal.ics", "text/calendar", uri -> write(uri, Study.calendar())));
    }

    private void write(Uri uri, String text) {
        Bg.run(() -> {
            Study.write(act.getContentResolver().openOutputStream(uri), text);
            return true;
        }, ok -> Ui.toast("Tersimpan."));
    }

    private String read(Uri uri) throws Exception {
        try (InputStream in = act.getContentResolver().openInputStream(uri)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            Blobs.copy(in, out);
            return out.toString("UTF-8");
        }
    }
}
