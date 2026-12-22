package com.example.luminaryspace.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Cloze {
    private static final Pattern PATTERN = Pattern.compile("\\{\\{c\\d+::(.+?)(?:::(.+?))?\\}\\}");

    private Cloze() {
    }

    public static boolean is(String text) {
        return PATTERN.matcher(text).find();
    }

    public static String masked(String text) {
        return PATTERN.matcher(text).replaceAll("**[...]**");
    }

    public static String filled(String text) {
        return PATTERN.matcher(text).replaceAll("**$1**");
    }

    public static String answers(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = PATTERN.matcher(text);
        while (m.find()) out.add(m.group(1));
        return String.join(", ", out);
    }
}
