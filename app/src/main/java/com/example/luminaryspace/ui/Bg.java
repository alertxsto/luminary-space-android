package com.example.luminaryspace.ui;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class Bg {
    private Bg() {
    }

    private static final ExecutorService pool = Executors.newFixedThreadPool(4);
    private static final Handler main = new Handler(Looper.getMainLooper());

    public static <T> void run(Callable<T> work, Consumer<T> done) {
        run(work, done, e -> Ui.toast(e.getMessage() == null ? e.toString() : e.getMessage()));
    }

    public static <T> void run(Callable<T> work, Consumer<T> done, Consumer<Throwable> failed) {
        pool.execute(() -> {
            try {
                T result = work.call();
                main.post(() -> done.accept(result));
            } catch (Throwable e) {
                main.post(() -> failed.accept(e));
            }
        });
    }

    public static void run(Callable<?> work) {
        run(work, r -> {
        });
    }

    public static void ui(Runnable r) {
        main.post(r);
    }
}
