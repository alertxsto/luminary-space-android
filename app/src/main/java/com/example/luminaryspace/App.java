package com.example.luminaryspace;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;

import com.example.luminaryspace.data.Db;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;

public class App extends Application {
    private static App instance;

    public static App get() {
        return instance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        PDFBoxResourceLoader.init(this);
        Db.init(this);
        if (getSharedPreferences("ui", MODE_PRIVATE).getBoolean("dynamic", true))
            com.google.android.material.color.DynamicColors.applyToActivitiesIfAvailable(this);
        applyTheme();
    }

    public static void applyTheme() {
        String mode = get().getSharedPreferences("ui", MODE_PRIVATE).getString("theme", "system");
        AppCompatDelegate.setDefaultNightMode(mode.equals("dark") ? AppCompatDelegate.MODE_NIGHT_YES
                : mode.equals("light") ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public String asset(String name) {
        try (java.io.InputStream in = getAssets().open(name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
