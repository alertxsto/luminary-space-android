package com.example.luminaryspace.study;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Formula {
    private final String src;
    private final Map<String, Double> vars;
    private int at;
    private int depth;

    private Formula(String src, Map<String, Double> vars) {
        this.src = src;
        this.vars = vars;
    }

    public static double eval(String expression, Map<String, Double> vars) {
        if (expression.length() > 240) throw new IllegalArgumentException("Rumus terlalu panjang.");
        Formula f = new Formula(expression, vars);
        double value = f.sum();
        f.skip();
        if (f.at < expression.length()) throw new IllegalArgumentException("Karakter tidak dikenal: " + expression.charAt(f.at));
        return value;
    }

    private void skip() {
        while (at < src.length() && Character.isWhitespace(src.charAt(at))) at++;
    }

    private boolean eat(String token) {
        skip();
        if (src.startsWith(token, at)) {
            at += token.length();
            return true;
        }
        return false;
    }

    private double sum() {
        if (++depth > 32) throw new IllegalArgumentException("Rumus terlalu bersarang.");
        double v = product();
        while (true) {
            if (eat("+")) v += product();
            else if (eat("-")) v -= product();
            else break;
        }
        depth--;
        return v;
    }

    private double product() {
        double v = unary();
        while (true) {
            skip();
            if (src.startsWith("**", at)) break;
            if (eat("*")) v *= unary();
            else if (eat("/")) v /= unary();
            else if (eat("%")) v %= unary();
            else break;
        }
        return v;
    }

    private double unary() {
        if (eat("-")) return -unary();
        if (eat("+")) return unary();
        double base = primary();
        if (eat("**") || eat("^")) return Math.pow(base, unary());
        return base;
    }

    private double primary() {
        skip();
        if (eat("(")) {
            double v = sum();
            if (!eat(")")) throw new IllegalArgumentException("Kurung tidak ditutup.");
            return v;
        }
        int start = at;
        while (at < src.length() && (Character.isDigit(src.charAt(at)) || src.charAt(at) == '.')) at++;
        if (at > start) return Double.parseDouble(src.substring(start, at));
        while (at < src.length() && (Character.isLetterOrDigit(src.charAt(at)) || src.charAt(at) == '_' || src.charAt(at) > 127)) at++;
        if (at == start) throw new IllegalArgumentException("Rumus tidak lengkap.");
        String name = src.substring(start, at);
        if (eat("(")) {
            List<Double> args = new ArrayList<>();
            if (!eat(")")) {
                do args.add(sum());
                while (eat(","));
                if (!eat(")")) throw new IllegalArgumentException("Kurung tidak ditutup.");
            }
            return call(name.toLowerCase(Locale.ROOT), args);
        }
        if (vars.containsKey(name)) return vars.get(name);
        if (name.equalsIgnoreCase("pi")) return Math.PI;
        if (name.equals("e") || name.equals("E")) return Math.E;
        throw new IllegalArgumentException("Variabel tidak dikenal: " + name);
    }

    private static double call(String name, List<Double> a) {
        double x = a.isEmpty() ? 0 : a.get(0);
        switch (name) {
            case "sqrt":
                return Math.sqrt(x);
            case "ln":
            case "log":
                return Math.log(x);
            case "log2":
                return Math.log(x) / Math.log(2);
            case "log10":
                return Math.log10(x);
            case "exp":
                return Math.exp(x);
            case "abs":
                return Math.abs(x);
            case "sin":
                return Math.sin(x);
            case "cos":
                return Math.cos(x);
            case "tan":
                return Math.tan(x);
            case "floor":
                return Math.floor(x);
            case "ceil":
                return Math.ceil(x);
            case "round":
                return Math.round(x);
            case "pow":
                return Math.pow(x, a.size() > 1 ? a.get(1) : 1);
            case "min":
                return a.stream().mapToDouble(d -> d).min().orElse(0);
            case "max":
                return a.stream().mapToDouble(d -> d).max().orElse(0);
            default:
                throw new IllegalArgumentException("Fungsi tidak dikenal: " + name);
        }
    }
}
