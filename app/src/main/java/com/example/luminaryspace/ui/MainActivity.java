package com.example.luminaryspace.ui;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.luminaryspace.R;
import com.example.luminaryspace.data.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class MainActivity extends AppCompatActivity {
    private final List<Screen> stack = new ArrayList<>();
    private int shownNight;
    private final Screen[] tabs = new Screen[4];
    private FrameLayout content;
    private LinearLayout shell;
    private com.google.android.material.bottomnavigation.BottomNavigationView nav;
    private Consumer<List<Uri>> picked;
    private Consumer<Uri> created;
    private ActivityResultLauncher<String[]> openFiles;
    private ActivityResultLauncher<String> createFile;
    private String pendingMime = "*/*";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        openFiles = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (picked != null && uris != null && !uris.isEmpty()) picked.accept(uris);
        });
        createFile = registerForActivityResult(new ActivityResultContracts.CreateDocument("*/*") {
            @Override
            public Intent createIntent(android.content.Context context, String input) {
                return super.createIntent(context, input).setType(pendingMime);
            }
        }, uri -> {
            if (created != null && uri != null) created.accept(uri);
        });
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        shownNight = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        Ui.theme(this);
        build();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                back();
            }
        });
        start();
    }

    private void build() {
        setContentView(R.layout.activity_main);
        shell = findViewById(R.id.shell);
        content = findViewById(R.id.content);
        nav = findViewById(R.id.bottom_nav);
        shell.setBackgroundColor(Ui.bg);
        nav.setOnItemSelectedListener(this::onNav);
        Ui.root = shell;
        Ui.anchorView = nav;
        ViewCompat.setOnApplyWindowInsetsListener(shell, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean navShown = nav.getVisibility() == View.VISIBLE;
            v.setPadding(bars.left, bars.top, bars.right, navShown ? 0 : Math.max(bars.bottom, ime.bottom));
            nav.setPadding(0, 0, 0, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        androidx.core.view.WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), shell);
        controller.setAppearanceLightStatusBars(!Ui.dark);
        controller.setAppearanceLightNavigationBars(!Ui.dark);
    }

    private boolean onNav(android.view.MenuItem item) {
        int index = item.getItemId() == R.id.nav_home ? 0 : item.getItemId() == R.id.nav_courses ? 1 : item.getItemId() == R.id.nav_review ? 2 : 3;
        if (tabs[index] != null && (stack.size() != 1 || stack.get(0) != tabs[index])) openTab(index);
        return true;
    }

    private void start() {
        stack.clear();
        if (Db.userId() == null) {
            startActivity(new Intent(this, AuthActivity.class));
            finish();
            return;
        }
        Bg.run(() -> {
            Db.open();
            return true;
        }, ok -> {
            saveProfile();
            tabs[0] = new HomeScreen();
            tabs[1] = new CoursesScreen();
            tabs[2] = new ReviewScreen();
            tabs[3] = new SettingsScreen();
            openTab(0);
        });
    }

    private void saveProfile() {
        Intent in = getIntent();
        if (!in.getBooleanExtra("new_account", false)) return;
        in.removeExtra("new_account");
        org.json.JSONObject prefs = com.example.luminaryspace.study.Study.preferences();
        com.example.luminaryspace.data.J.put(prefs, "study_program", in.getStringExtra("program"));
        com.example.luminaryspace.data.J.put(prefs, "daily_target_min", in.getIntExtra("daily_target", 60));
        Db.put("prefs", prefs);
    }

    public void signedOut() {
        Db.logout();
        java.util.Arrays.fill(tabs, null);
        startActivity(new Intent(this, AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void show(Screen screen) {
        screen.act = this;
        stack.add(screen);
        render();
    }

    public void push(Screen screen) {
        if (!stack.isEmpty()) stack.get(stack.size() - 1).onHide();
        show(screen);
    }

    public void pop() {
        if (stack.size() <= 1) return;
        Screen gone = stack.remove(stack.size() - 1);
        gone.onHide();
        render();
    }

    public void openTab(int index) {
        for (Screen s : stack) s.onHide();
        stack.clear();
        tabs[index].view = null;
        show(tabs[index]);
    }

    public void refreshTop(Screen screen) {
        if (!stack.isEmpty() && stack.get(stack.size() - 1) == screen) render();
    }

    private void render() {
        Screen top = stack.get(stack.size() - 1);
        content.removeAllViews();
        content.addView(top.view(), new FrameLayout.LayoutParams(-1, -1));
        boolean rootTab = stack.size() == 1 && top.tab();
        nav.setVisibility(rootTab ? View.VISIBLE : View.GONE);
        ViewCompat.requestApplyInsets(shell);
        int active = -1;
        for (int i = 0; i < tabs.length; i++) if (tabs[i] == top) active = i;
        if (active >= 0) {
            int id = new int[]{R.id.nav_home, R.id.nav_courses, R.id.nav_review, R.id.nav_settings}[active];
            if (nav.getSelectedItemId() != id) {
                nav.setOnItemSelectedListener(null);
                nav.setSelectedItemId(id);
                nav.setOnItemSelectedListener(this::onNav);
            }
        }
        top.onShow();
    }

    private void back() {
        if (stack.isEmpty()) {
            finish();
            return;
        }
        Screen top = stack.get(stack.size() - 1);
        if (top.onBack()) return;
        if (stack.size() > 1) pop();
        else if (top.tab() && top != tabs[0]) openTab(0);
        else finish();
    }

    public void pick(String[] types, Consumer<List<Uri>> done) {
        picked = done;
        openFiles.launch(types);
    }

    public void create(String name, String mime, Consumer<Uri> done) {
        created = done;
        pendingMime = mime;
        createFile.launch(name);
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        int night = config.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean flipped = night != shownNight;
        shownNight = night;
        super.onConfigurationChanged(config);
        if (flipped) {
            recreate();
            return;
        }
        Ui.theme(this);
        build();
        for (Screen s : stack) s.view = null;
        for (Screen s : tabs) if (s != null) s.view = null;
        if (!stack.isEmpty()) render();
    }
}
