package com.example.luminaryspace.ui;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;

import org.json.JSONObject;

public class CourseScreen extends Screen {
    static final String[] NAMES = {"Ringkasan", "Materi", "Agent", "Catatan", "Latihan", "Lab"};
    final String courseId;
    int tab;
    public String firstPrompt, pinMaterial;
    private final Screen[] panes = new Screen[NAMES.length];
    private FrameLayout frame;
    private com.google.android.material.tabs.TabLayout strip;

    public CourseScreen(String courseId, int tab) {
        this.courseId = courseId;
        this.tab = tab;
    }

    public void select(int index) {
        if (index == tab && frame != null && frame.getChildCount() > 0) return;
        if (panes[tab] != null) panes[tab].onHide();
        if (strip != null && strip.getSelectedTabPosition() != index) strip.selectTab(strip.getTabAt(index));
        tab = index;
        showPane();
    }

    public ChatPane chat() {
        return (ChatPane) pane(2);
    }

    private Screen pane(int i) {
        if (panes[i] == null) {
            switch (i) {
                case 0:
                    panes[i] = new SummaryPane(this);
                    break;
                case 1:
                    panes[i] = new MaterialsPane(this);
                    break;
                case 2:
                    panes[i] = new ChatPane(this);
                    break;
                case 3:
                    panes[i] = new NotesPane(this);
                    break;
                case 4:
                    panes[i] = new PracticePane(this);
                    break;
                default:
                    panes[i] = new LabPane(this);
            }
            panes[i].act = act;
        }
        return panes[i];
    }

    @Override
    protected View create() {
        JSONObject course = Db.get("courses", courseId);
        LinearLayout page = Ui.col();
        page.setBackgroundColor(Ui.bg);
        View bar = Ui.bar(course == null ? "" : J.str(course, "name"), () -> act.pop(),
                Ui.iconButton("⋯", v -> Ui.menu(new String[]{"Ubah mata kuliah", "Cari di mata kuliah ini", "Hapus mata kuliah"}, which -> {
                    if (which == 0) act.push(new CourseFormScreen(courseId));
                    else if (which == 1) act.push(new SearchScreen(courseId));
                    else Ui.confirm("Hapus mata kuliah ini beserta semua materi, catatan, dan kartunya?", () -> {
                            com.example.luminaryspace.study.Study.deleteCourse(courseId);
                            act.pop();
                        });
                })));
        page.addView(bar);
        strip = Ui.tabs(NAMES, tab, this::select);
        page.addView(strip);
        frame = new FrameLayout(act);
        page.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    void showPane() {
        frame.removeAllViews();
        Screen p = pane(tab);
        p.act = act;
        frame.addView(p.view(), new FrameLayout.LayoutParams(-1, -1));
        p.onShow();
    }

    @Override
    protected void onShow() {
        if (Db.get("courses", courseId) == null) {
            act.pop();
            return;
        }
        showPane();
        if (firstPrompt != null && !firstPrompt.isEmpty() && tab == 2) {
            String prompt = firstPrompt;
            firstPrompt = null;
            chat().prefill(prompt, pinMaterial);
            pinMaterial = null;
        }
    }

    @Override
    protected void onHide() {
        if (panes[tab] != null) panes[tab].onHide();
    }

    @Override
    protected boolean onBack() {
        return panes[tab] != null && panes[tab].onBack();
    }
}
