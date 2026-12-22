package com.example.luminaryspace.ai;

import android.text.Html;

import com.example.luminaryspace.data.J;

import org.json.JSONObject;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WebSearch {
    private WebSearch() {
    }

    private interface Source {
        List<JSONObject> fetch() throws IOException;
    }

    private static String encode(String text) throws IOException {
        return URLEncoder.encode(text, "UTF-8");
    }

    private static String plain(String html) {
        return Html.fromHtml(html, 0).toString().replaceAll("\\s+", " ").trim();
    }

    private static JSONObject hit(String title, String url, String snippet, String source, boolean pdf) {
        return J.obj("title", title, "url", url, "pdf_url", pdf ? url : null, "snippet", snippet, "source", source, "is_pdf", pdf);
    }

    private static List<JSONObject> openAlex(String query, int limit) throws IOException {
        List<JSONObject> out = new ArrayList<>();
        String body = Net.text("https://api.openalex.org/works?search=" + encode(query) + "&filter=open_access.is_oa:true&per-page=" + Math.min(limit, 8));
        for (JSONObject w : J.list(J.parse(body), "results")) {
            JSONObject best = J.sub(w, "best_oa_location");
            String pdf = J.str(best, "pdf_url");
            String url = !pdf.isEmpty() ? pdf : J.str(best, "landing_page_url", J.str(w, "doi"));
            if (!url.isEmpty()) out.add(hit(J.str(w, "display_name"), url, J.str(w, "publication_year"), "openalex", !pdf.isEmpty()));
        }
        return out;
    }

    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile("(?s)<" + name + ">(.*?)</" + name + ">").matcher(xml);
        return m.find() ? plain(m.group(1)) : "";
    }

    private static List<JSONObject> arxiv(String query) throws IOException {
        List<JSONObject> out = new ArrayList<>();
        Matcher entry = Pattern.compile("(?s)<entry>(.*?)</entry>").matcher(Net.text("https://export.arxiv.org/api/query?search_query=all:" + encode(query) + "&max_results=3"));
        while (entry.find()) {
            String id = tag(entry.group(1), "id");
            String summary = tag(entry.group(1), "summary");
            if (!id.isEmpty())
                out.add(hit(tag(entry.group(1), "title"), id.replace("/abs/", "/pdf/"), summary.substring(0, Math.min(240, summary.length())), "arxiv", true));
        }
        return out;
    }

    private static List<JSONObject> duckDuckGo(String query, int limit) throws IOException {
        List<JSONObject> out = new ArrayList<>();
        String html = Net.text("https://html.duckduckgo.com/html/?q=" + encode(query));
        Matcher link = Pattern.compile("(?s)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>(.*?)(?=class=\"result__a\"|$)").matcher(html);
        while (link.find() && out.size() < limit) {
            String url = link.group(1).replace("&amp;", "&");
            Matcher wrapped = Pattern.compile("[?&]uddg=([^&]+)").matcher(url);
            if (wrapped.find()) url = URLDecoder.decode(wrapped.group(1), "UTF-8");
            if (!url.startsWith("http") || url.contains("duckduckgo.com/y.js")) continue;
            Matcher snippet = Pattern.compile("(?s)class=\"result__snippet\"[^>]*>(.*?)</a>").matcher(link.group(3));
            out.add(hit(plain(link.group(2)), url, snippet.find() ? plain(snippet.group(1)) : "", "web", url.matches("(?i).*\\.pdf($|\\?.*)")));
        }
        return out;
    }

    public static List<JSONObject> search(String query, String mode, int limit) {
        List<Source> sources = new ArrayList<>();
        if (mode.equals("pdf") || mode.equals("all")) sources.add(() -> duckDuckGo(query + " filetype:pdf", limit));
        if (mode.equals("web") || mode.equals("all")) sources.add(() -> duckDuckGo(query, limit));
        if (!mode.equals("web")) {
            sources.add(() -> openAlex(query, limit));
            sources.add(() -> arxiv(query));
        }
        List<List<JSONObject>> lists = new ArrayList<>();
        for (Source source : sources) {
            try {
                lists.add(source.fetch());
            } catch (IOException | RuntimeException unavailable) {
                lists.add(new ArrayList<>());
            }
        }
        Set<String> seen = new HashSet<>();
        List<JSONObject> out = new ArrayList<>();
        boolean more = true;
        for (int i = 0; more && out.size() < limit; i++) {
            more = false;
            for (List<JSONObject> list : lists) {
                if (i >= list.size()) continue;
                more = true;
                if (out.size() < limit && seen.add(J.str(list.get(i), "url"))) out.add(list.get(i));
            }
        }
        return out;
    }
}
