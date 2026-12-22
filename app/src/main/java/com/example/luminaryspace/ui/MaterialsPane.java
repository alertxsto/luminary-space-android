package com.example.luminaryspace.ui;

import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;

import com.example.luminaryspace.R;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.io.InputStream;
import java.util.List;

public class MaterialsPane extends Screen {
    private final CourseScreen host;
    private LinearLayout list;

    MaterialsPane(CourseScreen host) {
        this.host = host;
    }

    @Override
    protected View create() {
        list = Ui.col();
        Ui.pad(list, 16, 4, 16, 96);
        return Ui.withFab(Ui.scroll(list), "Unggah", R.drawable.ic_add, v -> upload());
    }

    private void upload() {
        String id = host.courseId;
        act.pick(new String[]{"application/pdf", "text/markdown", "text/plain"}, uris -> {
            Ui.toast("Mengunggah " + uris.size() + " file...");
            for (Uri uri : uris)
                Bg.run(() -> {
                    try (InputStream in = act.getContentResolver().openInputStream(uri)) {
                        return Study.addMaterial(id, in, nameOf(uri), null, "slide", true, "");
                    }
                }, m -> {
                    Ui.toast(J.str(m, "title") + " ditambahkan.");
                    onShow();
                });
        });
    }

    private String nameOf(Uri uri) {
        try (Cursor c = act.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int at = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (at >= 0) return c.getString(at);
            }
        }
        return "materi.pdf";
    }

    @Override
    protected void onShow() {
        String id = host.courseId;
        list.removeAllViews();
        LinearLayout actions = Ui.row();
        actions.addView(Ui.tonal("Dari URL", v -> Ui.ask("Unduh dari URL", "https://...", "", url -> {
            if (url.isEmpty()) return;
            Ui.toast("Mengunduh...");
            Bg.run(() -> Study.fromUrl(id, url, null, "book", true, true), m -> {
                Ui.toast(J.str(m, "title") + " ditambahkan.");
                onShow();
            });
        })));
        list.addView(actions, Ui.fill());
        list.addView(Ui.space(8));

        List<JSONObject> materials = Study.materials(id);
        if (materials.isEmpty()) list.addView(Ui.empty(R.drawable.ic_file, "Belum ada materi", "Unggah PDF, Markdown, atau teks. Study Agent juga bisa mencarikan referensi."), Ui.fill());
        for (JSONObject m : materials) {
            String mid = J.str(m, "id");
            LinearLayout card = Ui.tappable(Ui.card(), v -> act.push(new ReaderScreen(mid, Math.max(1, m.optInt("last_page", 1)))));
            Ui.pad(card, 16, 12, 4, 12);
            LinearLayout head = Ui.row();
            head.addView(Ui.leading(R.drawable.ic_file));
            LinearLayout text = Ui.col();
            text.addView(Ui.heading(J.str(m, "title")));
            String status = J.str(m, "index_status");
            text.addView(Ui.small(J.str(m, "filename") + (m.optInt("page_count") > 0 ? " · " + m.optInt("page_count") + " hal." : "")));
            text.addView(Ui.space(6));
            LinearLayout tags = Ui.row();
            tags.addView(Ui.badge(status.equals("indexed") ? "Bisa dicari" : status.equals("error") ? "Teks tidak terbaca" : "Belum diindeks",
                    status.equals("indexed") ? Ui.ok : Ui.muted));
            if (m.optInt("page_count") > 0 && m.optInt("last_page") > 1)
                tags.addView(Ui.small("   Terakhir hal. " + m.optInt("last_page")));
            text.addView(tags);
            head.addView(text, Ui.weight(1));
            head.addView(Ui.iconButton("⋯", v -> menu(m)));
            card.addView(head);
            list.addView(card, Ui.margin(Ui.fill(), 0, 0, 0, 10));
        }
    }

    private void menu(JSONObject m) {
        String mid = J.str(m, "id");
        Ui.menu(new String[]{"Tanya Study Agent", "Indeks ulang", "Ubah judul", "Hapus"}, which -> {
            if (which == 0) {
                host.select(2);
                host.chat().prefill("Ringkas materi \"" + J.str(m, "title") + "\" dan jelaskan poin pentingnya.", mid);
            } else if (which == 1) {
                Ui.toast("Mengindeks...");
                Bg.run(() -> Study.index(mid), n -> {
                    Ui.toast(n + " halaman berteks.");
                    onShow();
                });
            } else if (which == 2) {
                Ui.ask("Judul materi", "Judul", J.str(m, "title"), t -> {
                    if (!t.isEmpty()) Db.patch("materials", mid, "title", t);
                    onShow();
                });
            } else {
                Ui.confirm("Hapus materi ini?", () -> {
                    Study.deleteMaterial(mid);
                    onShow();
                });
            }
        });
    }
}
