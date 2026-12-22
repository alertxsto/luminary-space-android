package com.example.luminaryspace.study;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.mozilla.javascript.ClassShutter;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CodeRunner {
    private CodeRunner() {
    }

    public static final class Result {
        public final StringBuilder out = new StringBuilder();
        public final StringBuilder err = new StringBuilder();
        public boolean timedOut;
        public long millis;

        public boolean ok() {
            return err.length() == 0 && !timedOut;
        }
    }

    public static final class Out {
        private final Result result;

        Out(Result result) {
            this.result = result;
        }

        public void out(String s) {
            result.out.append(s).append('\n');
        }

        public void err(String s) {
            result.err.append(s).append('\n');
        }
    }

    public static final class In {
        private final List<String> lines;

        In(String stdin) {
            lines = new ArrayList<>(java.util.Arrays.asList(stdin.split("\n", -1)));
        }

        public String next() {
            return lines.isEmpty() ? "" : lines.remove(0);
        }
    }

    private static volatile long deadline;

    private static final ContextFactory FACTORY = new ContextFactory() {
        @Override
        protected Context makeContext() {
            Context c = super.makeContext();
            c.setOptimizationLevel(-1);
            c.setInstructionObserverThreshold(20000);
            c.setClassShutter(new ClassShutter() {
                @Override
                public boolean visibleToScripts(String name) {
                    return name.equals(Out.class.getName()) || name.equals(In.class.getName());
                }
            });
            return c;
        }

        @Override
        protected void observeInstructionCount(Context cx, int count) {
            if (System.currentTimeMillis() > deadline) throw new Error("timeout");
        }
    };

    private static final String PRELUDE = "var console={log:function(){__out.out(Array.prototype.map.call(arguments,function(a){return typeof a==='object'?JSON.stringify(a):String(a)}).join(' '))}};"
            + "console.info=console.debug=console.log;console.warn=console.error=function(){__out.err(Array.prototype.join.call(arguments,' '))};"
            + "var print=console.log;var input=function(){return __in.next()};var readline=input;"
            + "var process={stdout:{write:function(s){__out.out(String(s))}}};";

    public static synchronized Result javascript(String code, String stdin) {
        Result result = new Result();
        long start = System.currentTimeMillis();
        deadline = start + 8000;
        Context cx = FACTORY.enterContext();
        try {
            Scriptable scope = cx.initStandardObjects();
            ScriptableObject.putProperty(scope, "__out", Context.javaToJS(new Out(result), scope));
            ScriptableObject.putProperty(scope, "__in", Context.javaToJS(new In(stdin), scope));
            cx.evaluateString(scope, PRELUDE, "prelude", 1, null);
            cx.evaluateString(scope, code, "kode", 1, null);
        } catch (Error e) {
            result.timedOut = true;
            result.err.append("Waktu eksekusi melebihi 8 detik.\n");
        } catch (Exception e) {
            result.err.append(e.getMessage()).append('\n');
        } finally {
            Context.exit();
        }
        result.millis = System.currentTimeMillis() - start;
        return result;
    }

    private static List<String> statements(String code) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '\'' || c == '"') quote = c;
            else if (c == ';') {
                if (!current.toString().trim().isEmpty()) out.add(current.toString().trim());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        if (!current.toString().trim().isEmpty()) out.add(current.toString().trim());
        return out;
    }

    public static Result sql(String code) {
        Result result = new Result();
        long start = System.currentTimeMillis();
        SQLiteDatabase db = SQLiteDatabase.create(null);
        try {
            for (String statement : statements(code)) {
                String word = statement.split("\\s+")[0].toUpperCase(Locale.ROOT);
                if (word.matches("SELECT|WITH|PRAGMA|EXPLAIN|VALUES")) {
                    try (Cursor c = db.rawQuery(statement, null)) {
                        table(result.out, c);
                    }
                } else {
                    db.execSQL(statement);
                    result.out.append(word).append(" OK\n");
                }
            }
        } catch (RuntimeException e) {
            result.err.append("SQL Error: ").append(e.getMessage()).append('\n');
        } finally {
            db.close();
        }
        result.millis = System.currentTimeMillis() - start;
        return result;
    }

    private static void table(StringBuilder out, Cursor c) {
        String[] names = c.getColumnNames();
        List<String[]> rows = new ArrayList<>();
        int[] widths = new int[names.length];
        for (int i = 0; i < names.length; i++) widths[i] = names[i].length();
        while (c.moveToNext() && rows.size() < 200) {
            String[] row = new String[names.length];
            for (int i = 0; i < names.length; i++) {
                row[i] = c.isNull(i) ? "NULL" : c.getString(i);
                widths[i] = Math.max(widths[i], row[i].length());
            }
            rows.add(row);
        }
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < names.length; i++) line.append(pad(names[i], widths[i])).append(i + 1 < names.length ? " | " : "");
        out.append(line).append('\n');
        out.append(line.toString().replaceAll("[^|]", "-").replace("|", "+")).append('\n');
        for (String[] row : rows) {
            for (int i = 0; i < names.length; i++) out.append(pad(row[i], widths[i])).append(i + 1 < names.length ? " | " : "");
            out.append('\n');
        }
        out.append('(').append(rows.size()).append(" baris)\n");
    }

    private static String pad(String s, int width) {
        StringBuilder b = new StringBuilder(s);
        while (b.length() < width) b.append(' ');
        return b.toString();
    }

    public static String normalize(String text) {
        StringBuilder out = new StringBuilder();
        for (String line : text.replace("\r", "").split("\n")) out.append(line.replaceAll("\\s+$", "")).append('\n');
        return out.toString().trim();
    }
}
