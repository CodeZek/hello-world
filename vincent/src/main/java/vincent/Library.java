package vincent;

import com.google.gson.*;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModInfo;

import java.nio.file.*;
import java.util.*;

/** What Vincent knows about mods in general. Shared by all worlds, so he only has to learn each mod once. */
final class Library {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static final class Effect { int uses; double damage; }

    private static final class Data {
        Map<String, String> about = new TreeMap<>();
        Map<String, String> notes = new TreeMap<>();
        /** What each superpower did to enemies so far. */
        Map<String, Effect> effects = new TreeMap<>();
        /** Recipe type to block, for machines the player pointed out. */
        Map<String, String> machines = new TreeMap<>();
    }

    private final Path file = FMLPaths.CONFIGDIR.get().resolve("vincent").resolve("mods.json");
    private Data data = new Data();
    private final Deque<IModInfo> todo = new ArrayDeque<>();
    private int total;

    Map<String, String> about() { return data.about; }
    Map<String, String> notes() { return data.notes; }
    Map<String, Effect> effects() { return data.effects; }
    Map<String, String> machines() { return data.machines; }
    int left() { return todo.size(); }
    int total() { return total; }

    void load() {
        try { if (Files.exists(file)) data = GSON.fromJson(Files.readString(file), Data.class); }
        catch (Exception e) { VincentMod.LOG.warn("Could not read {}, starting over: {}", file, e.toString()); }
        if (data == null) data = new Data();
        if (data.about == null) data.about = new TreeMap<>();
        if (data.notes == null) data.notes = new TreeMap<>();
        if (data.machines == null) data.machines = new TreeMap<>();
        if (data.effects == null) data.effects = new TreeMap<>();
    }

    boolean dirty;

    void save() {
        dirty = false;
        try { Files.createDirectories(file.getParent()); Files.writeString(file, GSON.toJson(data)); }
        catch (Exception e) { VincentMod.LOG.warn("Could not save {}: {}", file, e.toString()); }
    }

    /** Queue the installed mods that bring no guide of their own and were not looked up before. */
    void plan(Guides guides) {
        todo.clear();
        for (IModInfo m : ModList.get().getMods())
            if (!m.getModId().matches("minecraft|forge|vincent") && guides.perMod.getOrDefault(m.getModId(), 0) < 3 && !data.about.containsKey(m.getModId())) todo.add(m);
        total = todo.size();
    }

    IModInfo next() { return todo.poll(); }

    /** Pages about installed mods, to be searched together with the guides. */
    List<Guides.Page> pages() {
        List<Guides.Page> l = new ArrayList<>();
        data.about.forEach((id, t) -> { if (!t.isBlank() && ModList.get().isLoaded(id)) Guides.add(l, id, "about " + id.replace('_', ' '), t); });
        return l;
    }
}
