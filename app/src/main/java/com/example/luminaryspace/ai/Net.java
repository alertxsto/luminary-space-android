package com.example.luminaryspace.ai;

import com.example.luminaryspace.App;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Iterator;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public final class Net {
    public static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build();

    private static final String AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    private Net() {
    }

    static Request.Builder request(String url, JSONObject headers) {
        Request.Builder builder = new Request.Builder().url(url);
        if (headers != null)
            for (Iterator<String> it = headers.keys(); it.hasNext(); ) {
                String key = it.next();
                builder.header(key, headers.optString(key));
            }
        return builder;
    }

    public static String text(String url) throws IOException {
        Request request = new Request.Builder().url(url).header("User-Agent", AGENT).build();
        try (Response response = CLIENT.newCall(request).execute()) {
            return response.isSuccessful() ? response.body().string() : "";
        }
    }

    public static File download(String url, long limit) throws IOException {
        Request request = new Request.Builder().url(url).header("User-Agent", AGENT).build();
        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Unduhan gagal (HTTP " + response.code() + ").");
            File file = File.createTempFile("unduh", ".bin", App.get().getCacheDir());
            try (InputStream in = response.body().byteStream(); OutputStream out = new FileOutputStream(file)) {
                byte[] buffer = new byte[65536];
                long total = 0;
                for (int n; (n = in.read(buffer)) > 0; ) {
                    total += n;
                    if (total > limit) {
                        file.delete();
                        throw new IOException("File terlalu besar (maksimal " + limit / 1048576 + " MB).");
                    }
                    out.write(buffer, 0, n);
                }
            }
            return file;
        }
    }
}
