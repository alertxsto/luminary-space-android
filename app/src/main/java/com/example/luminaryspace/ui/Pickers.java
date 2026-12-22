package com.example.luminaryspace.ui;

import com.example.luminaryspace.ai.Providers;
import com.example.luminaryspace.data.J;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class Pickers {
    private Pickers() {
    }

    public static final String[] LEVELS = {"off", "minimal", "low", "medium", "high", "xhigh", "max"};
    public static final String[] LEVEL_NAMES = {"Mati", "Minimal", "Rendah", "Sedang", "Tinggi", "Sangat tinggi", "Maks"};

    public static void model(BiConsumer<String, String> done) {
        List<String[]> models = Providers.models();
        if (models.isEmpty()) {
            Ui.toast("Belum ada provider aktif. Isi API key di Setelan.");
            return;
        }
        String[] labels = new String[models.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = models.get(i)[2] + "  ·  " + models.get(i)[1];
        Ui.menu(labels, which -> done.accept(models.get(which)[0], models.get(which)[1]));
    }

    public static void thinking(Consumer<String> done) {
        Ui.menu(LEVEL_NAMES, which -> done.accept(LEVELS[which]));
    }

    public static String levelName(String level) {
        for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i].equals(level)) return LEVEL_NAMES[i];
        return level;
    }

    public static String modelName(String provider, String model) {
        if (model.isEmpty()) return "Pilih model";
        return model;
    }

    public static String providerName(String id) {
        for (org.json.JSONObject p : Providers.list()) if (J.str(p, "id").equals(id)) return J.str(p, "name");
        return "";
    }
}
