package com.example.luminaryspace.data;

import android.net.Uri;

import com.example.luminaryspace.App;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public final class Blobs {
    private Blobs() {
    }

    public static File path(String name) {
        File dir = new File(App.get().getFilesDir(), "blobs/" + Db.userId());
        dir.mkdirs();
        return new File(dir, name);
    }

    private static StorageReference remote(String name) {
        if (!Db.cloud()) return null;
        try {
            return FirebaseStorage.getInstance().getReference("users/" + Db.userId() + "/" + name);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[65536];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
    }

    public static File save(String name, InputStream in) throws IOException {
        File file = path(name);
        try (InputStream source = in; OutputStream out = new FileOutputStream(file)) {
            copy(source, out);
        }
        StorageReference target = remote(name);
        if (target != null) target.putFile(Uri.fromFile(file));
        return file;
    }

    public static File save(String name, File source) throws IOException {
        return save(name, new FileInputStream(source));
    }

    public static File load(String name) {
        File file = path(name);
        if (file.exists()) return file;
        StorageReference source = remote(name);
        if (source == null) return null;
        try {
            File partial = new File(file.getPath() + ".part");
            Tasks.await(source.getFile(partial));
            return partial.renameTo(file) ? file : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static void delete(String name) {
        path(name).delete();
        StorageReference target = remote(name);
        if (target != null) target.delete();
    }
}
