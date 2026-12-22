package com.example.luminaryspace.ui;

import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.luminaryspace.data.Db;

public class AuthScreen extends Screen {
    private boolean register;

    @Override
    protected View create() {
        LinearLayout page = Ui.col();
        page.setGravity(Gravity.CENTER_VERTICAL);
        Ui.pad(page, 28, 24, 28, 24);
        page.setBackgroundColor(Ui.bg);

        page.addView(Ui.leading(com.example.luminaryspace.R.drawable.ic_book, Ui.pc, Ui.onPc), Ui.margin(Ui.lp(Ui.dp(40), Ui.dp(40)), 0, 0, 0, 20));
        TextView name = Ui.text("Luminary Space", 32, Ui.ink);
        page.addView(name);
        page.addView(Ui.space(4));
        page.addView(Ui.body(register ? "Buat akun baru untuk mulai belajar." : "Masuk untuk lanjut belajar."));
        page.addView(Ui.space(28));

        EditText user = Ui.input("Nama pengguna", "");
        EditText pass = Ui.input("Password (min. 8 karakter)", "");
        user.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        Ui.password(pass);
        page.addView(user, Ui.fill());
        page.addView(Ui.space(12));
        page.addView(pass, Ui.fill());
        page.addView(Ui.space(8));

        TextView error = Ui.text("", 13, Ui.danger);
        page.addView(error);
        page.addView(Ui.space(6));

        TextView go = Ui.button(register ? "Daftar" : "Masuk", null);
        go.setOnClickListener(v -> {
            error.setText("");
            go.setEnabled(false);
            String u = user.getText().toString(), p = pass.getText().toString();
            Bg.run(() -> {
                if (register) Db.register(u, p);
                else Db.login(u, p);
                return true;
            }, done -> act.signedIn(), e -> {
                error.setText(e.getMessage() == null ? e.toString() : e.getMessage());
                go.setEnabled(true);
            });
        });
        page.addView(go, Ui.lp(-1, Ui.dp(52)));
        page.addView(Ui.space(12));

        TextView toggle = Ui.flat(register ? "Sudah punya akun? Masuk" : "Belum punya akun? Daftar", null);
        toggle.setOnClickListener(v -> {
            register = !register;
            rebuild();
        });
        page.addView(toggle, Ui.fill());

        if (!Db.cloud()) {
            page.addView(Ui.space(18));
            TextView note = Ui.small("Firebase belum terpasang, akun dan data disimpan di perangkat ini saja.");
            note.setGravity(Gravity.CENTER);
            page.addView(note);
        }
        return Ui.scroll(page);
    }
}
