package com.example.luminaryspace.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.luminaryspace.R;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.function.IntConsumer;

public final class Ui {
    private Ui() {
    }

    public static Context cx;
    public static View root, anchorView;
    public static boolean dark;
    public static int bg, rail, surface, recessed, border, ink, ink2, muted, hi, hiInk, hiOn, ok, danger, pc, onPc, sc, onSc, lowest;
    private static View menuAnchor;

    private static int attr(int attr, int fallback) {
        return MaterialColors.getColor(cx, attr, fallback);
    }

    public static void theme(Context context) {
        cx = context;
        dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = attr(com.google.android.material.R.attr.colorSurface, Color.WHITE);
        rail = attr(com.google.android.material.R.attr.colorSurfaceContainer, bg);
        surface = attr(com.google.android.material.R.attr.colorSurfaceContainer, bg);
        lowest = attr(com.google.android.material.R.attr.colorSurfaceContainerLowest, bg);
        recessed = attr(com.google.android.material.R.attr.colorSurfaceContainerHighest, bg);
        border = attr(com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY);
        ink = attr(com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        ink2 = attr(com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY);
        muted = ink2;
        hi = attr(androidx.appcompat.R.attr.colorPrimary, Color.BLUE);
        hiOn = attr(com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
        hiInk = hi;
        pc = attr(com.google.android.material.R.attr.colorPrimaryContainer, hi);
        onPc = attr(com.google.android.material.R.attr.colorOnPrimaryContainer, ink);
        sc = attr(com.google.android.material.R.attr.colorSecondaryContainer, recessed);
        onSc = attr(com.google.android.material.R.attr.colorOnSecondaryContainer, ink);
        danger = attr(androidx.appcompat.R.attr.colorError, Color.RED);
        ok = dark ? 0xFF6FD28A : 0xFF1B7F3B;
    }

    public static int dp(float v) {
        return Math.round(v * cx.getResources().getDisplayMetrics().density);
    }

    public static int color(String hex, int fallback) {
        try {
            return Color.parseColor(hex);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public static int tint(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static GradientDrawable box(int fill, int stroke, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(Math.max(1, dp(1)), stroke);
        return d;
    }

    public static Drawable press() {
        return new RippleDrawable(ColorStateList.valueOf(tint(ink, 24)), null, new android.graphics.drawable.ColorDrawable(Color.WHITE));
    }

    public static Drawable ripple(Drawable base) {
        return new RippleDrawable(ColorStateList.valueOf(tint(ink, 24)), base, null);
    }

    public static void pad(View v, float l, float t, float r, float b) {
        v.setPadding(dp(l), dp(t), dp(r), dp(b));
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, -2, w);
    }

    public static LinearLayout.LayoutParams margin(LinearLayout.LayoutParams p, float l, float t, float r, float b) {
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    static final class Field extends TextInputEditText {
        TextInputLayout layout;
        boolean password;

        Field(Context context) {
            super(new ContextThemeWrapper(context, R.style.OverlayOutlinedField));
        }
    }

    private static TextInputLayout wrap(Field f) {
        TextInputLayout layout = new TextInputLayout(new ContextThemeWrapper(cx, R.style.OverlayOutlinedField));
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        layout.setHint(f.getHint());
        f.setHint(null);
        layout.addView(f, new LinearLayout.LayoutParams(-1, -2));
        if (f.password) {
            layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
            layout.setTypeface(android.graphics.Typeface.DEFAULT);
        }
        f.layout = layout;
        return layout;
    }

    static final class Col extends LinearLayout {
        Col(Context context) {
            super(context);
        }

        @Override
        public void addView(View child, int index, ViewGroup.LayoutParams params) {
            if (child instanceof Field && child.getParent() == null) {
                TextInputLayout layout = wrap((Field) child);
                super.addView(layout, index, params);
            } else super.addView(child, index, params);
        }
    }

    public static LinearLayout col() {
        LinearLayout l = new Col(cx);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row() {
        LinearLayout l = new Col(cx);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static View space(float h) {
        View v = new View(cx);
        v.setLayoutParams(lp(1, dp(h)));
        return v;
    }

    public static View divider() {
        View v = new View(cx);
        v.setBackgroundColor(border);
        v.setLayoutParams(lp(-1, Math.max(1, dp(1))));
        return v;
    }

    public static TextView text(String s, float sp, int color) {
        TextView t = new TextView(cx);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    public static TextView title(String s) {
        TextView t = text(s, 24, ink);
        t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        return t;
    }

    public static TextView heading(String s) {
        TextView t = text(s, 16, ink);
        t.setTypeface(medium());
        return t;
    }

    public static TextView small(String s) {
        return text(s, 12.5f, muted);
    }

    public static TextView body(String s) {
        return text(s, 14.5f, ink2);
    }

    public static TextView label(String s) {
        TextView t = text(s, 13, hi);
        t.setTypeface(medium());
        return t;
    }

    private static MaterialButton make(int theme, String label, View.OnClickListener click) {
        Context c = theme == 0 ? cx : new ContextThemeWrapper(cx, theme);
        MaterialButton b = new MaterialButton(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setOnClickListener(click);
        return b;
    }

    public static TextView button(String label, View.OnClickListener click) {
        return make(0, label, click);
    }

    public static TextView tonal(String label, View.OnClickListener click) {
        return make(R.style.OverlayTonalButton, label, click);
    }

    public static TextView ghost(String label, View.OnClickListener click) {
        return make(R.style.OverlayOutlinedButton, label, click);
    }

    public static TextView flat(String label, View.OnClickListener click) {
        return make(R.style.OverlayTextButton, label, click);
    }

    public static TextView danger(String label, View.OnClickListener click) {
        MaterialButton b = make(R.style.OverlayOutlinedButton, label, click);
        b.setTextColor(danger);
        b.setStrokeColor(ColorStateList.valueOf(tint(danger, 120)));
        b.setRippleColor(ColorStateList.valueOf(tint(danger, 40)));
        return b;
    }

    public static TextView chip(String label, boolean on, View.OnClickListener click) {
        Chip c = new Chip(new ContextThemeWrapper(cx, R.style.OverlayFilterChip));
        c.setText(label);
        c.setCheckable(true);
        c.setChecked(on);
        c.setOnClickListener(v -> {
            c.setChecked(on);
            click.onClick(v);
        });
        return c;
    }

    public static TextView assist(String label, View.OnClickListener click) {
        Chip c = new Chip(new ContextThemeWrapper(cx, R.style.OverlayAssistChip));
        c.setText(label);
        c.setOnClickListener(click);
        return c;
    }

    public static TextView badge(String label, int color) {
        TextView t = text(label, 11.5f, color);
        t.setTypeface(medium());
        pad(t, 8, 3, 8, 3);
        t.setBackground(box(tint(color, 34), 0, 8));
        return t;
    }

    public static EditText input(String hint, String value) {
        Field e = new Field(cx);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    public static EditText area(String hint, String value, int lines) {
        EditText e = input(hint, value);
        e.setSingleLine(false);
        e.setMinLines(lines);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    public static void password(EditText e) {
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (e instanceof Field) ((Field) e).password = true;
    }

    public static void error(EditText e, String message) {
        if (e instanceof Field && ((Field) e).layout != null) ((Field) e).layout.setError(message);
    }

    public static LinearLayout card() {
        LinearLayout c = col();
        pad(c, 16, 14, 16, 14);
        c.setBackground(box(surface, 0, 16));
        return c;
    }

    public static LinearLayout tappable(LinearLayout c, View.OnClickListener click) {
        c.setBackground(ripple(box(surface, 0, 16)));
        c.setOnClickListener(click);
        return c;
    }

    public static ScrollView scroll(View child) {
        ScrollView s = new ScrollView(cx);
        s.setFillViewport(true);
        s.addView(child);
        return s;
    }

    public static HorizontalScrollView hscroll(View child) {
        HorizontalScrollView s = new HorizontalScrollView(cx);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(child);
        return s;
    }

    public static void toast(String message) {
        if (root != null && root.isAttachedToWindow()) {
            Snackbar bar = Snackbar.make(root, message, Snackbar.LENGTH_LONG);
            if (anchorView != null && anchorView.getVisibility() == View.VISIBLE) bar.setAnchorView(anchorView);
            bar.show();
        } else Toast.makeText(cx, message, Toast.LENGTH_LONG).show();
    }

    public static void confirm(String message, Runnable yes) {
        new MaterialAlertDialogBuilder(cx).setMessage(message).setNegativeButton("Batal", null)
                .setPositiveButton("Ya", (d, w) -> yes.run()).show();
    }

    public static void form(String title, View body, String okLabel, Runnable onOk) {
        LinearLayout box = col();
        pad(box, 24, 8, 24, 0);
        box.addView(body);
        new MaterialAlertDialogBuilder(cx).setTitle(title).setView(scroll(box)).setNegativeButton("Batal", null)
                .setPositiveButton(okLabel, (d, w) -> onOk.run()).show();
    }

    public static void menu(String[] labels, IntConsumer pick) {
        View anchor = menuAnchor;
        menuAnchor = null;
        if (anchor != null && anchor.isAttachedToWindow()) {
            PopupMenu popup = new PopupMenu(anchor.getContext(), anchor, Gravity.END);
            for (int i = 0; i < labels.length; i++) popup.getMenu().add(0, i, i, labels[i]);
            popup.setOnMenuItemClickListener(item -> {
                pick.accept(item.getItemId());
                return true;
            });
            popup.show();
            return;
        }
        new MaterialAlertDialogBuilder(cx).setItems(labels, (d, which) -> pick.accept(which)).show();
    }

    public static void ask(String title, String hint, String value, java.util.function.Consumer<String> done) {
        EditText e = input(hint, value);
        LinearLayout holder = col();
        holder.addView(e, fill());
        form(title, holder, "Simpan", () -> done.accept(e.getText().toString().trim()));
    }

    private static int icon(String glyph) {
        switch (glyph) {
            case "+":
                return R.drawable.ic_add;
            case "⋯":
                return R.drawable.ic_more;
            case "⌕":
                return R.drawable.ic_search;
            case "✎":
                return R.drawable.ic_edit;
            case "◉":
                return R.drawable.ic_visibility;
            case "☰":
                return R.drawable.ic_list;
            case "×":
                return R.drawable.ic_close;
            case "‹":
                return R.drawable.ic_prev;
            case "›":
                return R.drawable.ic_next;
            default:
                return R.drawable.ic_more;
        }
    }

    public static MaterialToolbar bar(String title, Runnable back, View... actions) {
        MaterialToolbar bar = new MaterialToolbar(cx);
        bar.setTitle(title);
        bar.setTitleTextColor(ink);
        bar.setBackgroundColor(bg);
        if (back != null) {
            bar.setNavigationIcon(R.drawable.ic_back);
            bar.setNavigationIconTint(ink);
            bar.setNavigationContentDescription("Kembali");
            bar.setNavigationOnClickListener(v -> back.run());
        }
        for (View a : actions) {
            androidx.appcompat.widget.Toolbar.LayoutParams p = new androidx.appcompat.widget.Toolbar.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.CENTER_VERTICAL);
            bar.addView(a, p);
        }
        bar.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(64)));
        return bar;
    }

    public static ImageButton iconButton(String glyph, View.OnClickListener click) {
        return iconButton(icon(glyph), click);
    }

    public static ImageButton iconButton(int res, View.OnClickListener click) {
        ImageButton b = new ImageButton(cx);
        b.setImageResource(res);
        b.setImageTintList(ColorStateList.valueOf(ink2));
        android.util.TypedValue tv = new android.util.TypedValue();
        cx.getTheme().resolveAttribute(android.R.attr.actionBarItemBackground, tv, true);
        b.setBackgroundResource(tv.resourceId);
        b.setScaleType(ImageButton.ScaleType.CENTER);
        b.setOnClickListener(v -> {
            menuAnchor = v;
            try {
                click.onClick(v);
            } finally {
                menuAnchor = null;
            }
        });
        return b;
    }

    public static TabLayout tabs(String[] names, int selected, IntConsumer pick) {
        TabLayout t = new TabLayout(cx);
        t.setTabMode(TabLayout.MODE_SCROLLABLE);
        t.setBackgroundColor(bg);
        for (int i = 0; i < names.length; i++) t.addTab(t.newTab().setText(names[i]), i == selected);
        t.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                pick.accept(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        return t;
    }

    public static android.widget.FrameLayout withFab(View content, String label, int icon, View.OnClickListener click) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(cx);
        f.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -1));
        ExtendedFloatingActionButton fab = new ExtendedFloatingActionButton(cx);
        fab.setText(label);
        fab.setIconResource(icon);
        fab.setOnClickListener(click);
        android.widget.FrameLayout.LayoutParams p = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        p.setMargins(0, 0, dp(16), dp(16));
        f.addView(fab, p);
        return f;
    }

    public static View leading(int res, int fill, int tint) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(cx);
        f.setBackground(box(fill, 0, 20));
        android.widget.ImageView i = new android.widget.ImageView(cx);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(tint));
        f.addView(i, new android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        f.setLayoutParams(margin(lp(dp(40), dp(40)), 0, 0, 14, 0));
        return f;
    }

    public static View empty(int icon, String title, String hint) {
        LinearLayout c = col();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        pad(c, 24, 56, 24, 24);
        c.addView(leading(icon), margin(lp(dp(40), dp(40)), 0, 0, 0, 14));
        TextView t = text(title, 18, ink);
        t.setGravity(Gravity.CENTER);
        c.addView(t, fill());
        TextView h = body(hint);
        h.setGravity(Gravity.CENTER);
        c.addView(h, margin(fill(), 0, 6, 0, 0));
        return c;
    }

    public static View leading(int res) {
        return leading(res, pc, onPc);
    }

    public static LinearLayout stat(String value, String label, int icon) {
        LinearLayout c = card();
        c.setBackground(box(sc, 0, 16));
        LinearLayout top = row();
        TextView v = text(value, 28, onSc);
        top.addView(v, weight(1));
        android.widget.ImageView i = new android.widget.ImageView(cx);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(onSc));
        top.addView(i, lp(dp(24), dp(24)));
        c.addView(top);
        TextView l = text(label, 13, onSc);
        c.addView(l);
        return c;
    }

    public static View dot(int color, float size) {
        View v = new View(cx);
        v.setBackground(box(color, 0, size));
        v.setLayoutParams(margin(lp(dp(size), dp(size)), 0, 0, 12, 0));
        return v;
    }

    public static void match(View v) {
        v.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
    }
}
