package vincent;

import com.google.gson.*;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Looks up a mod or item on Modrinth and on Minecraft wikis. Only the search term itself is sent, never the chat. */
final class Web {
    record Hit(String source, String title, String text) {}

    private final HttpClient http = HttpClient.newBuilder().executor(VincentMod.POOL).connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build();

    /** Never fails; returns an empty list if nothing useful was found. */
    CompletableFuture<List<Hit>> lookup(String term, boolean isMod) {
        String q = URLEncoder.encode(term, StandardCharsets.UTF_8);
        List<CompletableFuture<Hit>> all = new ArrayList<>();
        if (isMod) all.add(modrinth(term, q));
        for (String wiki : VincentMod.WIKIS.get()) all.add(wiki(wiki, term, q));
        if (!isMod) all.add(modrinth(term, q));
        return CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).thenApply(x -> all.stream().map(CompletableFuture::join).filter(Objects::nonNull).toList());
    }

    private CompletableFuture<JsonElement> get(String url) {
        HttpRequest r;
        try { r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).header("User-Agent", "vincent-minecraft-mod/0.1").build(); }
        catch (IllegalArgumentException e) { return CompletableFuture.failedFuture(e); }
        return http.sendAsync(r, HttpResponse.BodyHandlers.ofString()).thenApply(x -> {
            if (x.statusCode() != 200) throw new IllegalStateException("HTTP " + x.statusCode());
            return JsonParser.parseString(x.body());
        });
    }

    private CompletableFuture<Hit> modrinth(String term, String q) {
        return get("https://api.modrinth.com/v2/search?limit=3&facets=%5B%5B%22project_type:mod%22%5D%5D&query=" + q).thenCompose(j -> {
            for (JsonElement h : j.getAsJsonObject().getAsJsonArray("hits")) {
                JsonObject o = h.getAsJsonObject();
                if (!similar(term, o.get("title").getAsString())) continue;
                return get("https://api.modrinth.com/v2/project/" + o.get("slug").getAsString()).thenApply(p -> new Hit("Modrinth", o.get("title").getAsString(),
                    cut(o.get("description").getAsString() + ". " + plain(p.getAsJsonObject().get("body").getAsString()), term)));
            }
            return CompletableFuture.completedFuture((Hit) null);
        }).exceptionally(e -> { VincentMod.LOG.info("Modrinth lookup failed: {}", e.toString()); return null; });
    }

    /** The Modrinth description of an installed mod; empty if it is unknown there or only a library. */
    CompletableFuture<String> about(String name, String id) {
        String q = URLEncoder.encode(name, StandardCharsets.UTF_8);
        return get("https://api.modrinth.com/v2/search?limit=4&facets=%5B%5B%22project_type:mod%22%5D%5D&query=" + q).thenCompose(j -> {
            for (JsonElement h : j.getAsJsonObject().getAsJsonArray("hits")) {
                JsonObject o = h.getAsJsonObject();
                String slug = o.get("slug").getAsString(), title = o.get("title").getAsString();
                if (!slug.replaceAll("[-_]", "").equalsIgnoreCase(id.replace("_", "")) && !new HashSet<>(Guides.words(name)).equals(new HashSet<>(Guides.words(title)))) continue;
                Set<String> kinds = new HashSet<>();
                o.getAsJsonArray("categories").forEach(c -> kinds.add(c.getAsString()));
                kinds.removeAll(Set.of("forge", "neoforge", "fabric", "quilt"));
                if (kinds.equals(Set.of("library"))) return CompletableFuture.completedFuture("");
                return get("https://api.modrinth.com/v2/project/" + slug).thenApply(p -> {
                    String t = title + ": " + o.get("description").getAsString() + ". " + plain(p.getAsJsonObject().get("body").getAsString());
                    return t.substring(0, Math.min(5000, t.length()));
                });
            }
            return CompletableFuture.completedFuture("");
        });
    }

    /** Works with every MediaWiki, so also with a mod's own wiki. */
    private CompletableFuture<Hit> wiki(String api, String term, String q) {
        return get(api + "?action=query&list=search&srlimit=5&format=json&srsearch=" + q).thenCompose(j -> {
            for (JsonElement h : j.getAsJsonObject().getAsJsonObject("query").getAsJsonArray("search")) {
                String title = h.getAsJsonObject().get("title").getAsString();
                if (!similar(term, title)) continue;
                return get(api + "?action=parse&prop=text&redirects=1&format=json&page=" + URLEncoder.encode(title, StandardCharsets.UTF_8))
                    .thenApply(p -> new Hit(URI.create(api).getHost(), title, article(p.getAsJsonObject().getAsJsonObject("parse").getAsJsonObject("text").get("*").getAsString())));
            }
            return CompletableFuture.completedFuture((Hit) null);
        }).exceptionally(e -> { VincentMod.LOG.info("Lookup on {} failed: {}", api, e.toString()); return null; });
    }

    /** All words of the shorter name must occur in the other one, so unrelated search hits are ignored. */
    static boolean similar(String a, String b) {
        Set<String> x = new HashSet<>(Guides.words(a)), y = new HashSet<>(Guides.words(b));
        if (x.isEmpty() || y.isEmpty()) return false;
        return y.containsAll(x) && y.size() <= x.size() + 2 || x.containsAll(y);
    }

    /** The opening of a wiki page plus its part about usage; only running text, no info boxes or tables. */
    static String article(String html) {
        String start = paragraphs(html, 700);
        var m = java.util.regex.Pattern.compile("id=\"(Usage|Uses|Use|Function|Mechanics|Behavior|Gameplay)\"").matcher(html);
        return m.find() ? start + " Usage: " + paragraphs(html.substring(m.end()), 1100) : paragraphs(html, 1500);
    }

    private static String paragraphs(String html, int max) {
        StringBuilder b = new StringBuilder();
        var m = java.util.regex.Pattern.compile("(?s)<p\\b[^>]*>(.*?)</p>").matcher(html);
        while (m.find() && b.length() < max) {
            String t = plain(m.group(1));
            if (t.length() > 30) b.append(t).append(' ');
        }
        return b.length() > max ? b.substring(0, max).replaceAll("\\s\\S*$", "") + "..." : b.toString().trim();
    }

    static String plain(String html) {
        return html.replaceAll("(?s)<(script|style|table|figure|sup|aside)\\b.*?</\\1>", " ").replaceAll("(?s)<!--.*?-->|<[^>]*>", " ").replaceAll("!?\\[([^\\]]*)]\\([^)]*\\)?", "$1")
            .replaceAll("&#160;|&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").replaceAll("&#?\\w+;", " ").replaceAll("https?://\\S+|[#*_`|>]{1,}", " ").replaceAll("\\s+", " ").trim();
    }

    private static String cut(String t, String term) {
        return t.length() <= 1500 ? t : t.substring(0, 1500).replaceAll("\\s\\S*$", "") + "...";
    }
}
