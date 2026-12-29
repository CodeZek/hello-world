package vincent;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.*;
import java.util.*;

/** What Vincent remembers between sessions; one readable file per world. */
public final class Memory {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public List<String> facts = new ArrayList<>();
    public List<String> diary = new ArrayList<>();
    public List<String> chat = new ArrayList<>();
    public Map<String, String> modNotes = new TreeMap<>();
    public Map<String, String> lookedUp = new LinkedHashMap<>();
    public String lastDeath = "";
    public boolean inWorld = true;
    private transient Path file;

    static Memory load(Path dir) {
        Path f = dir.resolve("memory.json");
        Memory m = null;
        try { if (Files.exists(f)) m = GSON.fromJson(Files.readString(f), Memory.class); }
        catch (Exception e) {
            VincentMod.LOG.error("Vincent's memory file is damaged; keeping a copy", e);
            try { Files.copy(f, dir.resolve("memory.broken.json"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
        }
        if (m == null) m = new Memory();
        m.file = f;
        return m;
    }

    void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling("memory.tmp");
            Files.writeString(tmp, GSON.toJson(this));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { VincentMod.LOG.error("Could not save Vincent's memory", e); }
    }

    void fact(String f) {
        f = f.trim();
        if (f.length() < 4 || facts.contains(f)) return;
        facts.add(f);
        while (facts.size() > 50) facts.remove(0);
        save();
    }

    void found(String term, String text) {
        lookedUp.put(term.toLowerCase(Locale.ROOT), text);
        while (lookedUp.size() > 80) lookedUp.remove(lookedUp.keySet().iterator().next());
        save();
    }

    void diary(String s) { diary.add(s); while (diary.size() > 40) diary.remove(0); }

    void line(String s) { chat.add(s); while (chat.size() > 24) chat.remove(0); }

    static <T> List<T> tail(List<T> l, int n) { return l.subList(Math.max(0, l.size() - n), l.size()); }
}
