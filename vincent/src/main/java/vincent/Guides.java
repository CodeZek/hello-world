package vincent;

import com.google.gson.*;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModFileInfo;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads every guide book, manual, ponder text and quest book that ships with the installed mods and makes it searchable.
 * Runs again at every start, so it always matches the mods that are installed now.
 */
public final class Guides {
    public record Page(String mod, String title, String text) {}

    private static final Pattern BOOK = Pattern.compile(".*/(patchouli_books|modonomicons?|manual|books?|[a-z0-9_]*guide[a-z0-9_]*|lexicon|codex|encyclopedia)/.*\\.(json|md|txt)$");
    private static final Pattern LOCALE = Pattern.compile("/_?([a-z]{2}_[a-z]{2})/");
    private static final Pattern LANG_KEY = Pattern.compile(".*(ponder|guide|manual|book|lexicon|codex|tooltip|tutorial|info|desc|entry|page|lore|usage|research).*");
    private static final Set<String> STOP = Set.of("the", "a", "an", "of", "to", "and", "is", "in", "it", "for", "on", "with", "you", "i", "me", "we", "how", "do", "does", "what", "can", "this", "that", "be", "are", "or", "as", "at", "your", "my", "will", "by", "from", "if", "make", "get", "need", "vincent", "should", "would", "could", "know", "about", "tell", "where", "when", "have");

    volatile List<Page> pages = List.of();
    volatile Map<String, Integer> perMod = Map.of();
    private volatile Map<String, List<int[]>> index = Map.of();
    private volatile double avg = 1;
    private int[] lengths = {};
    private volatile boolean ready;

    boolean ready() { return ready; }

    void load(Path world) {
        List<Page> out = new ArrayList<>();
        for (IModFileInfo f : ModList.get().getModFiles()) {
            String id = f.getMods().isEmpty() ? "" : f.getMods().get(0).getModId();
            if (id.equals("minecraft") || id.equals("forge") || id.equals("vincent")) continue;
            try { scan(f.getFile().getSecureJar().getRootPath(), id, out); }
            catch (Exception e) { VincentMod.LOG.warn("Could not read guides of {}: {}", id, e.toString()); }
        }
        for (String dir : List.of("patchouli_books", "config/ftbquests/quests", "config/heracles/quests", "config/betterquesting"))
            try { quests(FMLPaths.GAMEDIR.get().resolve(dir), out); } catch (Exception e) { VincentMod.LOG.warn("Could not read {}: {}", dir, e.toString()); }
        finish(out);
    }

    /** Add pages; ones that are already there are skipped. */
    synchronized void addAll(List<Page> more) {
        LinkedHashSet<Page> all = new LinkedHashSet<>(pages);
        if (all.addAll(more)) finish(new ArrayList<>(all));
    }

    void finish(List<Page> out) {
        Map<String, List<int[]>> idx = new HashMap<>();
        Map<String, Integer> count = new TreeMap<>();
        int[] len = new int[out.size()];
        long total = 0;
        for (int i = 0; i < out.size(); i++) {
            Page p = out.get(i);
            count.merge(p.mod, 1, Integer::sum);
            Map<String, Integer> tf = new HashMap<>();
            for (String w : words(p.mod + " " + p.title + " " + p.title + " " + p.text)) { tf.merge(w, 1, Integer::sum); len[i]++; }
            total += len[i];
            final int id = i;
            tf.forEach((w, n) -> idx.computeIfAbsent(w, k -> new ArrayList<>()).add(new int[]{id, n}));
        }
        avg = Math.max(1, (double) total / Math.max(1, out.size()));
        lengths = len;
        index = idx;
        pages = List.copyOf(out);
        perMod = count;
        ready = true;
        VincentMod.LOG.info("Vincent read {} guide pages from {} mods: {}", out.size(), count.size(), count);
    }

    private void scan(Path root, String id, List<Page> out) throws Exception {
        Map<String, String> lang = new HashMap<>();
        List<Path> books = new ArrayList<>();
        for (String top : List.of("assets", "data")) {
            Path dir = root.resolve(top);
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> s = Files.walk(dir)) {
                for (Path p : (Iterable<Path>) s::iterator) {
                    String n = p.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                    if (n.endsWith("/lang/en_us.json")) readLang(p, lang);
                    else if (BOOK.matcher(n).matches() && !n.contains("/recipes/") && !n.contains("/loot_tables/") && !n.contains("/advancements/") && !n.contains("/models/") && !n.contains("/textures/")) {
                        var m = LOCALE.matcher(n);
                        if (!m.find() || m.group(1).equals("en_us")) books.add(p);
                    }
                }
            }
        }
        Set<String> used = new HashSet<>();
        for (Path p : books) {
            try {
                String raw = Files.readString(p), file = p.getFileName().toString();
                String title = file.replaceAll("\\.\\w+$", "").replace('_', ' ');
                if (file.endsWith(".json")) {
                    JsonElement j = JsonParser.parseString(raw);
                    StringBuilder b = new StringBuilder();
                    collect(j, "", lang, used, b);
                    if (j.isJsonObject()) for (String k : List.of("name", "title")) if (j.getAsJsonObject().has(k) && j.getAsJsonObject().get(k).isJsonPrimitive()) { title = clean(resolve(j.getAsJsonObject().get(k).getAsString(), lang, used)); break; }
                    add(out, id, title, b.toString());
                } else {
                    raw = raw.replaceAll("(?s)^---.*?---", "").replaceAll("<[^>]{1,200}>", " ").replaceAll("!?\\[([^\\]]*)]\\([^)]*\\)", "$1");
                    add(out, id, title, raw);
                }
            } catch (Exception ignored) {}
        }
        // Text that only exists as translations: Create's ponder scenes, tooltips, item descriptions.
        Map<String, StringBuilder> groups = new TreeMap<>();
        new TreeMap<>(lang).forEach((k, t) -> {
            if (used.contains(k) || t.length() < 25 || !LANG_KEY.matcher(k).matches() || k.contains("config") || k.contains("subtitle") || k.contains("command")) return;
            String[] part = k.split("\\.");
            String g = part.length > 3 ? String.join(" ", part[1], part[2]) : part.length > 1 ? part[1] : k;
            groups.computeIfAbsent(g.replace('_', ' '), x -> new StringBuilder()).append(t).append(". ");
        });
        groups.forEach((g, t) -> add(out, id, g, t.toString()));
    }

    private static void readLang(Path p, Map<String, String> lang) {
        try {
            for (var e : JsonParser.parseString(Files.readString(p)).getAsJsonObject().entrySet())
                if (e.getValue().isJsonPrimitive()) lang.put(e.getKey(), e.getValue().getAsString());
        } catch (Exception ignored) {}
    }

    private static String resolve(String s, Map<String, String> lang, Set<String> used) {
        String t = lang.get(s);
        if (t == null) return s;
        used.add(s);
        return t;
    }

    private static void collect(JsonElement j, String key, Map<String, String> lang, Set<String> used, StringBuilder b) {
        if (j.isJsonArray()) j.getAsJsonArray().forEach(e -> collect(e, key, lang, used, b));
        else if (j.isJsonObject()) j.getAsJsonObject().entrySet().forEach(e -> collect(e.getValue(), e.getKey(), lang, used, b));
        else if (j.isJsonPrimitive() && j.getAsJsonPrimitive().isString()) {
            String s = j.getAsString(), t = resolve(s, lang, used);
            if (t != s || key.matches("text\\d*|title|name|description|subtitle|header|translate") && (t.contains(" ") || key.matches("title|name"))) b.append(t).append(". ");
        }
    }

    static String clean(String s) {
        return s.replaceAll("\\$\\((br2?|li\\d?|p)\\)", " ").replaceAll("\\$\\([^)]*\\)|/\\$", "").replaceAll("[§&][0-9a-fk-or]", "").replaceAll("(?<!\\w)_|_(?!\\w)", "").replaceAll("\\\\n|\\s+", " ").replaceAll("(\\. ?){2,}", ". ").trim();
    }

    static void add(List<Page> out, String mod, String title, String raw) {
        String t = clean(raw);
        if (t.length() < 25) return;
        for (int i = 0; i < t.length() && i < 24000; ) {
            int end = Math.min(t.length(), i + 700);
            if (end < t.length()) { int dot = t.lastIndexOf(". ", end); if (dot > i + 250) end = dot + 1; }
            out.add(new Page(mod, title, t.substring(i, end).trim()));
            i = end;
        }
    }

    private static void quests(Path dir, List<Page> out) throws Exception {
        if (!Files.isDirectory(dir)) return;
        Pattern str = Pattern.compile("(title|subtitle|description|text|name)\"?\\s*:\\s*(\\[[^\\]]*]|\"(?:[^\"\\\\]|\\\\.)*\")");
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) s.filter(x -> x.toString().matches(".*\\.(snbt|json|hocon)"))::iterator) {
                var l = LOCALE.matcher(p.toString().replace('\\', '/'));
                if (l.find() && !l.group(1).equals("en_us")) continue;
                StringBuilder b = new StringBuilder();
                var m = str.matcher(Files.readString(p));
                while (m.find()) b.append(m.group(2).replaceAll("[\\[\\]\"]", " ")).append(". ");
                add(out, "quests", p.getFileName().toString().replaceAll("\\.\\w+$", "").replace('_', ' '), b.toString());
            }
        }
    }

    static List<String> words(String s) {
        List<String> l = new ArrayList<>();
        for (String w : s.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (w.length() < 2 || STOP.contains(w)) continue;
            if (w.length() > 4 && w.endsWith("ies")) w = w.substring(0, w.length() - 3) + "y";
            else if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) w = w.substring(0, w.length() - 1);
            l.add(w);
        }
        return l;
    }

    /** BM25 search. */
    List<Page> search(String query, int max) {
        Map<Integer, Double> score = new HashMap<>();
        for (String w : new HashSet<>(words(query))) {
            List<int[]> hits = index.get(w);
            if (hits == null) continue;
            double idf = Math.log(1 + (pages.size() - hits.size() + 0.5) / (hits.size() + 0.5));
            for (int[] h : hits) score.merge(h[0], idf * h[1] * 2.2 / (h[1] + 1.2 * (0.25 + 0.75 * lengths[h[0]] / avg)), Double::sum);
        }
        return score.entrySet().stream().filter(e -> e.getValue() > 11 || e.getValue() > 2.5 && titled(query, pages.get(e.getKey()))).sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(max).map(e -> pages.get(e.getKey())).toList();
    }

    private static boolean titled(String query, Page p) {
        Set<String> t = new HashSet<>(words(p.title));
        return words(query).stream().anyMatch(t::contains);
    }

    /** The first pages of a mod's guide, preferring introductions. */
    String intro(String mod, int chars) {
        StringBuilder b = new StringBuilder();
        pages.stream().filter(p -> p.mod.equals(mod)).sorted(Comparator.comparingInt(p -> p.title.toLowerCase(Locale.ROOT).matches(".*(intro|start|begin|basic|welcome|first|overview|about|index).*") ? 0 : 1)).forEach(p -> { if (b.length() < chars) b.append(p.title).append(": ").append(p.text).append("\n"); });
        return b.substring(0, Math.min(chars, b.length()));
    }
}
