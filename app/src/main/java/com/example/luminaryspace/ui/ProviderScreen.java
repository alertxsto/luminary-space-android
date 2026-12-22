package com.example.luminaryspace.ui;

import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.example.luminaryspace.ai.Providers;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

public class ProviderScreen extends Screen {
    private final String id;
    private JSONObject row;
    private LinearLayout models;

    public ProviderScreen(String id) {
        this.id = id;
    }

    @Override
    protected View create() {
        row = id == null ? J.obj("id", Db.id("prv"), "slug", Db.id("c"), "kind", "openai", "base_url", "", "api_key", "",
                "models", new JSONArray(), "enabled", true, "is_builtin", false, "created_at", System.currentTimeMillis()) : Db.get("ai_providers", id);
        boolean builtin = row.optBoolean("is_builtin");
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        page.addView(Ui.bar(id == null ? "Provider baru" : J.str(row, "name"), () -> act.pop()));
        LinearLayout form = Ui.col();
        Ui.pad(form, 16, 4, 16, 24);

        EditText name = Ui.input("Nama", J.str(row, "name"));
        EditText url = Ui.input("Base URL", J.str(row, "base_url"));
        EditText key = Ui.input(J.str(row, "api_key").isEmpty() ? "API key" : "API key (terisi)", J.str(row, "api_key"));
        Ui.password(key);
        if (!builtin) {
            form.addView(name, Ui.fill());
            form.addView(Ui.space(14));
            form.addView(Ui.small("Jenis API"));
            LinearLayout kinds = Ui.row();
            String[] labels = {"OpenAI Chat", "OpenAI Responses", "Anthropic", "Gemini"};
            for (int i = 0; i < 4; i++) {
                String kind = Providers.KINDS[i];
                kinds.addView(Ui.chip(labels[i], J.str(row, "kind").equals(kind), v -> {
                    J.put(row, "kind", kind);
                    for (int c = 0; c < kinds.getChildCount(); c++) {
                        android.widget.TextView chip = (android.widget.TextView) kinds.getChildAt(c);
                        boolean on = Providers.KINDS[c].equals(kind);
                        chip.setTextColor(on ? Ui.hiOn : Ui.ink2);
                        chip.setBackground(on ? Ui.box(Ui.hi, 0, 99) : Ui.box(0, Ui.border, 99));
                    }
                }), Ui.margin(Ui.lp(-2, -2), 0, 4, 6, 0));
            }
            form.addView(Ui.hscroll(kinds));
            form.addView(Ui.space(14));
            form.addView(url, Ui.fill());
            form.addView(Ui.space(14));
        }
        form.addView(key, Ui.fill());
        form.addView(Ui.space(10));

        LinearLayout switchRow = Ui.row();
        switchRow.addView(Ui.text("Aktif", 14.5f, Ui.ink), Ui.weight(1));
        com.google.android.material.materialswitch.MaterialSwitch toggle = new com.google.android.material.materialswitch.MaterialSwitch(act);
        toggle.setChecked(row.optBoolean("enabled"));
        toggle.setOnCheckedChangeListener((b, on) -> J.put(row, "enabled", on));
        switchRow.addView(toggle);
        form.addView(switchRow, Ui.fill());
        form.addView(Ui.space(14));

        LinearLayout head = Ui.row();
        head.addView(Ui.heading("Model"), Ui.weight(1));
        head.addView(Ui.ghost("Ambil dari server", v -> {
            JSONObject draft = J.copy(row);
            J.put(draft, "api_key", key.getText().toString().trim().isEmpty() ? J.str(row, "api_key") : key.getText().toString().trim());
            if (!builtin) J.put(draft, "base_url", url.getText().toString().trim());
            Bg.run(() -> Providers.remoteModels(draft), found -> {
                if (found.isEmpty()) Ui.toast("Server tidak mengembalikan model.");
                else {
                    J.put(row, "models", J.array(found));
                    drawModels();
                    Ui.toast(found.size() + " model ditemukan.");
                }
            });
        }));
        form.addView(head, Ui.fill());
        models = Ui.col();
        form.addView(models, Ui.fill());
        drawModels();
        form.addView(Ui.space(6));
        form.addView(Ui.ghost("Tambah model manual", v -> Ui.ask("ID model", "mis. gpt-5.4", "", text -> {
            if (text.isEmpty()) return;
            JSONArray list = J.arr(row, "models");
            list.put(J.obj("id", text));
            J.put(row, "models", list);
            drawModels();
        })), Ui.fill());

        form.addView(Ui.space(18));
        form.addView(Ui.button("Simpan", v -> {
            String typed = key.getText().toString().trim();
            if (!typed.isEmpty()) J.put(row, "api_key", typed);
            if (!builtin) {
                if (name.getText().toString().trim().isEmpty() || url.getText().toString().trim().isEmpty()) {
                    Ui.toast("Nama dan Base URL wajib diisi.");
                    return;
                }
                J.put(row, "name", name.getText().toString().trim());
                J.put(row, "base_url", url.getText().toString().trim().replaceAll("/+$", ""));
            }
            if (!typed.isEmpty() && !row.optBoolean("enabled") && id != null) J.put(row, "enabled", true);
            Db.put("ai_providers", row);
            act.pop();
        }), Ui.fill());
        if (!builtin && id != null) {
            form.addView(Ui.space(8));
            form.addView(Ui.danger("Hapus provider", v -> Ui.confirm("Hapus provider ini?", () -> {
                Db.delete("ai_providers", id);
                act.pop();
            })), Ui.fill());
        }
        page.addView(Ui.scroll(form), new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    private void drawModels() {
        models.removeAllViews();
        List<JSONObject> list = J.list(row, "models");
        if (list.isEmpty()) models.addView(Ui.small("Belum ada model."));
        for (int i = 0; i < list.size(); i++) {
            int index = i;
            LinearLayout line = Ui.row();
            Ui.pad(line, 0, 6, 0, 6);
            line.addView(Ui.text(J.str(list.get(i), "id"), 14, Ui.ink), Ui.weight(1));
            line.addView(Ui.iconButton("×", v -> {
                JSONArray kept = new JSONArray();
                for (int k = 0; k < list.size(); k++) if (k != index) kept.put(list.get(k));
                J.put(row, "models", kept);
                drawModels();
            }));
            models.addView(line, Ui.fill());
        }
    }
}
