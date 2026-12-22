package com.example.luminaryspace.study;

import com.example.luminaryspace.data.J;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class Pdf {
    private Pdf() {
    }

    private static PDDocument open(File file) throws IOException {
        return PDDocument.load(file, MemoryUsageSetting.setupMixed(32L * 1024 * 1024));
    }

    private static String text(PDFTextStripper stripper, PDDocument doc, int page) throws IOException {
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(doc).replaceAll("[ \\t]+", " ").trim();
    }

    public static List<String> pages(File file, int from, int to, int[] count) throws IOException {
        try (PDDocument doc = open(file)) {
            PDFTextStripper stripper = new PDFTextStripper();
            List<String> out = new ArrayList<>();
            if (count != null) count[0] = doc.getNumberOfPages();
            for (int p = Math.max(1, from); p <= Math.min(doc.getNumberOfPages(), to); p++)
                out.add(text(stripper, doc, p));
            return out;
        }
    }

    public static JSONObject inspect(File file) throws IOException {
        try (PDDocument doc = open(file)) {
            JSONArray toc = new JSONArray();
            if (doc.getDocumentCatalog().getDocumentOutline() != null)
                walk(doc, doc.getDocumentCatalog().getDocumentOutline(), 1, toc);
            String preview = doc.getNumberOfPages() > 0 ? text(new PDFTextStripper(), doc, 1) : "";
            return J.obj("page_count", doc.getNumberOfPages(), "toc", toc, "preview", preview.substring(0, Math.min(1200, preview.length())));
        }
    }

    private static void walk(PDDocument doc, PDOutlineNode node, int level, JSONArray out) {
        for (PDOutlineItem item : node.children()) {
            if (out.length() >= 200) return;
            try {
                int page = item.findDestinationPage(doc) == null ? 1 : doc.getPages().indexOf(item.findDestinationPage(doc)) + 1;
                out.put(J.obj("title", item.getTitle(), "page", page, "level", level));
            } catch (IOException | RuntimeException broken) {
            }
            if (level < 3) walk(doc, item, level + 1, out);
        }
    }
}
