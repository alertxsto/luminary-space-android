package com.example.luminaryspace.ui;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.example.luminaryspace.data.Blobs;
import com.example.luminaryspace.data.Db;
import com.example.luminaryspace.data.J;
import com.example.luminaryspace.study.Study;

import org.json.JSONObject;

import java.io.File;

public class ReaderScreen extends Screen {
    private final String materialId;
    private int page;
    private int pages = 1;
    private float zoom = 1f;
    private boolean textMode;
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private File file;
    private JSONObject material;
    private ImageView image;
    private TextView text, counter;
    private ScrollView scroll;
    private int generation;

    public ReaderScreen(String materialId, int page) {
        this.materialId = materialId;
        this.page = Math.max(1, page);
    }

    @Override
    protected View create() {
        material = Db.get("materials", materialId);
        LinearLayout root = Ui.col();
        root.setBackgroundColor(Ui.recessed);
        root.addView(Ui.bar(material == null ? "" : J.str(material, "title"), () -> act.pop(),
                Ui.iconButton("☰", v -> menu())));
        scroll = new ScrollView(act);
        HorizontalScrollView sideways = new HorizontalScrollView(act);
        LinearLayout holder = Ui.col();
        holder.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        image = new ImageView(act);
        image.setAdjustViewBounds(true);
        image.setBackgroundColor(Color.WHITE);
        text = Ui.text("", 15, Ui.ink);
        Ui.pad(text, 16, 12, 16, 12);
        holder.addView(image);
        holder.addView(text);
        sideways.addView(holder);
        scroll.addView(sideways, new ScrollView.LayoutParams(-1, -2));
        sideways.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout controls = Ui.row();
        controls.setBackgroundColor(Ui.rail);
        Ui.pad(controls, 8, 4, 8, 4);
        controls.addView(Ui.iconButton("‹", v -> go(page - 1)));
        counter = Ui.text("", 14, Ui.ink);
        counter.setGravity(android.view.Gravity.CENTER);
        counter.setOnClickListener(v -> Ui.ask("Ke halaman", "1-" + pages, String.valueOf(page), s -> {
            try {
                go(Integer.parseInt(s));
            } catch (NumberFormatException ignored) {
                Ui.toast("Masukkan angka.");
            }
        }));
        controls.addView(counter, Ui.weight(1));
        controls.addView(Ui.iconButton("›", v -> go(page + 1)));
        root.addView(controls);
        open();
        return root;
    }

    private void menu() {
        Ui.menu(new String[]{textMode ? "Tampilan halaman" : "Tampilan teks", "Perbesar", "Perkecil", "Beri penanda halaman ini", "Daftar penanda", "Tanya Study Agent tentang halaman ini"}, which -> {
            if (which == 0) {
                textMode = !textMode;
                draw();
            } else if (which == 1 || which == 2) {
                zoom = Math.max(1f, Math.min(3f, zoom + (which == 1 ? 0.5f : -0.5f)));
                draw();
            } else if (which == 3) {
                Db.put("bookmarks", J.obj("id", Db.id("bkm"), "course_id", J.str(material, "course_id"), "material_id", materialId, "page", page,
                        "title", J.str(material, "title") + " hal. " + page, "created_at", Study.now()));
                Ui.toast("Penanda disimpan.");
            } else if (which == 4) {
                java.util.List<JSONObject> marks = Db.where("bookmarks", "material_id", materialId);
                if (marks.isEmpty()) {
                    Ui.toast("Belum ada penanda.");
                    return;
                }
                String[] labels = new String[marks.size()];
                for (int i = 0; i < labels.length; i++) labels[i] = "Hal. " + marks.get(i).optInt("page");
                Ui.menu(labels, w -> go(marks.get(w).optInt("page")));
            } else {
                CourseScreen screen = new CourseScreen(J.str(material, "course_id"), 2);
                screen.firstPrompt = "Jelaskan isi halaman " + page + " dari materi \"" + J.str(material, "title") + "\".";
                screen.pinMaterial = materialId;
                act.pop();
                act.push(screen);
            }
        });
    }

    private void open() {
        if (material == null) return;
        Bg.run(() -> {
            file = Blobs.load(materialId);
            if (file == null) throw new Exception("File materi belum ada di perangkat ini.");
            if (Study.isPdf(material)) {
                descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                renderer = new PdfRenderer(descriptor);
                return renderer.getPageCount();
            }
            return Study.readPages(file, false, 1, 1).optInt("page_count");
        }, count -> {
            pages = Math.max(1, count);
            page = Math.min(page, pages);
            draw();
        });
    }

    private void go(int target) {
        page = Math.max(1, Math.min(pages, target));
        draw();
    }

    private void draw() {
        if (file == null) return;
        counter.setText(page + " / " + pages);
        Db.patch("materials", materialId, "last_page", page, "last_opened_at", Study.now());
        scroll.scrollTo(0, 0);
        int mine = ++generation;
        boolean asText = textMode || !Study.isPdf(material);
        image.setVisibility(asText ? View.GONE : View.VISIBLE);
        text.setVisibility(asText ? View.VISIBLE : View.GONE);
        if (asText) {
            text.setText("Memuat...");
            Bg.run(() -> Study.readPages(file, Study.isPdf(material), page, page), data -> {
                if (mine != generation) return;
                org.json.JSONArray list = J.arr(data, "pages");
                String content = list.length() == 0 ? "" : J.str(list.optJSONObject(0), "text");
                text.setText(content.isEmpty() ? "Halaman ini tidak punya teks yang terbaca." : content);
            });
            return;
        }
        int width = (int) (act.getResources().getDisplayMetrics().widthPixels * zoom);
        image.setLayoutParams(new LinearLayout.LayoutParams(width, -2));
        Bg.run(() -> {
            synchronized (this) {
                PdfRenderer.Page p = renderer.openPage(page - 1);
                try {
                    int w = Math.min(2400, width * 2);
                    int h = Math.max(1, Math.round(w * (p.getHeight() / (float) p.getWidth())));
                    Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    p.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return bitmap;
                } finally {
                    p.close();
                }
            }
        }, bitmap -> {
            if (mine == generation) image.setImageBitmap(bitmap);
        });
    }

    @Override
    protected void onHide() {
        close();
    }

    private synchronized void close() {
        try {
            if (renderer != null) renderer.close();
            if (descriptor != null) descriptor.close();
        } catch (Exception ignored) {
            renderer = null;
        }
        renderer = null;
        descriptor = null;
        file = null;
        view = null;
    }
}
