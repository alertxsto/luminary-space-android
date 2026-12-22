package com.example.luminaryspace.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.luminaryspace.R;
import com.example.luminaryspace.data.Db;
import com.google.android.material.checkbox.MaterialCheckBox;

public class AuthActivity extends AppCompatActivity {
    public static final String[] PROGRAMS = {"Informatika", "Sistem Informasi", "Lainnya"};
    private boolean register;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.theme(this);
        if (Db.userId() != null) {
            openMain(null);
            return;
        }
        build();
    }

    private void openMain(Intent extras) {
        Intent intent = new Intent(this, MainActivity.class);
        if (extras != null) intent.putExtras(extras);
        startActivity(intent);
        finish();
    }

    private void build() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.bg);
        Ui.root = frame;
        Ui.anchorView = null;

        LinearLayout page = Ui.col();
        page.setGravity(Gravity.CENTER_VERTICAL);
        Ui.pad(page, 28, 24, 28, 24);

        page.addView(Ui.leading(R.drawable.ic_book, Ui.pc, Ui.onPc), Ui.margin(Ui.lp(Ui.dp(40), Ui.dp(40)), 0, 0, 0, 20));
        page.addView(Ui.text("Luminary Space", 32, Ui.ink));
        page.addView(Ui.space(4));
        page.addView(Ui.body(register ? "Buat akun baru untuk mulai belajar." : "Masuk untuk lanjut belajar."));
        page.addView(Ui.space(24));

        EditText user = Ui.input("Nama pengguna", "");
        EditText pass = Ui.input("Password (min. 8 karakter)", "");
        user.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        Ui.password(pass);
        page.addView(user, Ui.fill());
        page.addView(Ui.space(12));
        page.addView(pass, Ui.fill());

        Spinner program = new Spinner(this);
        SeekBar target = new SeekBar(this);
        MaterialCheckBox agree = new MaterialCheckBox(this);
        if (register) {
            page.addView(Ui.space(16));
            page.addView(Ui.label("Program studi"));
            page.addView(Ui.space(4));
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, PROGRAMS);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            program.setAdapter(adapter);
            program.setBackground(Ui.box(Ui.bg, Ui.border, 4));
            Ui.pad(program, 8, 8, 8, 8);
            page.addView(program, Ui.lp(-1, Ui.dp(52)));

            page.addView(Ui.space(16));
            TextView targetLabel = Ui.label("Target belajar per hari: 60 menit");
            page.addView(targetLabel);
            target.setMax(15);
            target.setProgress(3);
            target.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    targetLabel.setText("Target belajar per hari: " + minutes(bar) + " menit");
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                }
            });
            page.addView(target, Ui.fill());

            page.addView(Ui.space(8));
            agree.setText("Saya setuju data belajar saya disimpan di akun ini");
            agree.setTextColor(Ui.ink);
            page.addView(agree, Ui.fill());
        }
        page.addView(Ui.space(8));

        TextView error = Ui.text("", 13, Ui.danger);
        page.addView(error);
        page.addView(Ui.space(6));

        TextView go = Ui.button(register ? "Daftar" : "Masuk", null);
        go.setOnClickListener(v -> {
            error.setText("");
            if (register && !agree.isChecked()) {
                error.setText("Centang persetujuan dulu untuk membuat akun.");
                return;
            }
            go.setEnabled(false);
            String u = user.getText().toString(), p = pass.getText().toString();
            Intent extras = new Intent();
            if (register) {
                extras.putExtra("new_account", true);
                extras.putExtra("program", PROGRAMS[program.getSelectedItemPosition()]);
                extras.putExtra("daily_target", minutes(target));
            }
            Bg.run(() -> {
                if (register) Db.register(u, p);
                else Db.login(u, p);
                return true;
            }, done -> openMain(extras), e -> {
                error.setText(e.getMessage() == null ? e.toString() : e.getMessage());
                go.setEnabled(true);
            });
        });
        page.addView(go, Ui.lp(-1, Ui.dp(52)));
        page.addView(Ui.space(12));

        TextView toggle = Ui.flat(register ? "Sudah punya akun? Masuk" : "Belum punya akun? Daftar", null);
        toggle.setOnClickListener(v -> {
            register = !register;
            build();
        });
        page.addView(toggle, Ui.fill());

        if (!Db.cloud()) {
            page.addView(Ui.space(18));
            TextView note = Ui.small("Firebase belum terpasang, akun dan data disimpan di perangkat ini saja.");
            note.setGravity(Gravity.CENTER);
            page.addView(note);
        }
        frame.addView(Ui.scroll(page), new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
    }

    private static int minutes(SeekBar bar) {
        return (bar.getProgress() + 1) * 15;
    }
}
