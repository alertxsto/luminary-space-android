package com.example.luminaryspace.ui;

import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;

import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.Markwon;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.ext.latex.JLatexMathPlugin;
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.ext.tasklist.TaskListPlugin;
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin;

public final class Md {
    private Md() {
    }

    public static Consumer<String> onCite;
    private static Markwon markwon;
    private static android.content.Context owner;

    private static Markwon engine() {
        if (markwon == null || owner != Ui.cx) {
            owner = Ui.cx;
            float px = 15 * Ui.cx.getResources().getDisplayMetrics().scaledDensity;
            markwon = Markwon.builder(Ui.cx)
                    .usePlugin(MarkwonInlineParserPlugin.create())
                    .usePlugin(JLatexMathPlugin.create(px, builder -> builder.inlinesEnabled(true)))
                    .usePlugin(TablePlugin.create(Ui.cx))
                    .usePlugin(StrikethroughPlugin.create())
                    .usePlugin(TaskListPlugin.create(Ui.cx))
                    .usePlugin(new AbstractMarkwonPlugin() {
                        @Override
                        public void configureConfiguration(MarkwonConfiguration.Builder builder) {
                            builder.linkResolver((view, link) -> {
                                if (link.startsWith("cite://")) {
                                    if (onCite != null) onCite.accept(link.substring(7));
                                } else {
                                    try {
                                        view.getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
                                    } catch (RuntimeException ignored) {
                                        Ui.toast("Tautan tidak bisa dibuka.");
                                    }
                                }
                            });
                        }
                    })
                    .build();
        }
        return markwon;
    }

    private static final Pattern DISPLAY = Pattern.compile("\\\\\\[(.+?)\\\\\\]", Pattern.DOTALL);
    private static final Pattern PAREN = Pattern.compile("\\\\\\((.+?)\\\\\\)");
    private static final Pattern DOLLAR = Pattern.compile("(?<![\\\\$])\\$(?![\\s$])([^$\\n]+?)(?<![\\s\\\\])\\$(?![\\d$])");

    private static String math(String text) {
        text = swap(DISPLAY, text, "\n$$\n", "\n$$\n");
        text = swap(PAREN, text, "$$", "$$");
        return swap(DOLLAR, text, "$$", "$$");
    }

    private static String swap(Pattern pattern, String text, String open, String close) {
        Matcher m = pattern.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find())
            m.appendReplacement(out, Matcher.quoteReplacement(open + m.group(1).trim() + close));
        m.appendTail(out);
        return out.toString();
    }

    public static String prepare(String text) {
        text = math(text);
        Matcher m = Pattern.compile("\\[\\[cite:([^|\\]]+)\\|([^|\\]]*)\\|(\\d+)\\]\\]").matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find())
            m.appendReplacement(out, Matcher.quoteReplacement("[" + m.group(2).trim() + ", hal. " + m.group(3) + "](cite://" + m.group(1).trim() + "/" + m.group(3) + ")"));
        m.appendTail(out);
        return out.toString();
    }

    public static void set(TextView view, String markdown) {
        engine().setMarkdown(view, prepare(markdown));
    }

    public static TextView passive(String markdown, float sp) {
        TextView t = view(markdown, sp);
        t.setMovementMethod(null);
        t.setClickable(false);
        t.setLongClickable(false);
        return t;
    }

    public static TextView view(String markdown, float sp) {
        TextView t = Ui.text("", sp, Ui.ink);
        t.setLinkTextColor(Ui.hiInk);
        set(t, markdown);
        return t;
    }
}
