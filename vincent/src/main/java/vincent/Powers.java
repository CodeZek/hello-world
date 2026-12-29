package vincent;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.fml.ModList;

import java.util.*;

/** Superpowers and suits. Everything that touches Palladium's own classes is in {@link Hero}, which only loads when that mod is installed. */
final class Powers {
    /** How a power is used: once, for a while after a press, switched on and off, or held. */
    enum Press { ONCE, TIMED, TOGGLE, HOLD }

    record Power(String id, String name, String about, String type, Press press, boolean on, boolean cooling, boolean emptyHand, double range, Object handle) {
        boolean offensive() {
            String s = (name + " " + id).toLowerCase(Locale.ROOT);
            if (s.matches(".*(mode|menu|trail|wheel|mask|helmet|night|sound|select|change|switch|open|close|summon suit|equip|heal|shield|flight|fly|size).*")) return false;
            return type.matches("EnergyBeamAbility|EnergyBlastAbility|ProjectileAbility") || s.matches(".*(blast|beam|laser|heat vision|missile|rocket|fire|shoot|shot|repulsor|lightning|bolt|strike|slam|smash|attack|unibeam|punch|explo|throw|web|freeze|ray|cannon|burst).*");
        }
        boolean flight() { return (name + " " + id).toLowerCase(Locale.ROOT).matches(".*(flight|fly|hover|levitat|jet|thruster|glide).*") && !offensive(); }
        String how() { return switch (press) { case ONCE -> "press"; case TIMED -> "timed"; case TOGGLE -> on ? "switched on" : "switch"; case HOLD -> "hold"; }; }
    }

    record Suit(String id, String name, List<Item> pieces) {}

    static final boolean ON = ModList.get().isLoaded("palladium");

    /** Powers with a key, unlocked right now. */
    static List<Power> usable(LivingEntity e) { return ON ? Hero.usable(e) : List.of(); }
    static void press(LivingEntity e, Power p, boolean down) { if (ON) Hero.press(e, p, down); }
    static boolean canFly(Vincent v) { return ON && Hero.canFly(v); }
    static boolean flying(LivingEntity e) { return ON && Hero.flying(e); }
    static void fly(Vincent v, boolean on) { if (ON) Hero.fly(v, on); }
    static void steer(Vincent v, boolean forward, boolean up) { if (ON) Hero.steer(v, forward, up); }
    /** Buy whatever power upgrades are affordable; returns the name of the one bought. */
    static String upgrade(Vincent v) { return ON ? Hero.upgrade(v) : null; }
    static List<Suit> suits() { return ON ? Hero.suits() : List.of(); }
    static List<Guides.Page> pages(net.minecraft.server.MinecraftServer s) { return ON ? Hero.pages(s) : List.of(); }
    static boolean tailoring(Recipe<?> r) { return ON && Hero.tailoring(r); }
    static List<ItemStack> tailored(Recipe<?> r) { return ON ? Hero.tailored(r) : List.of(); }
    static Task tailor(Bot b, Recipe<?> r) { return Hero.tailor(b, r); }

    static Suit suitOf(Item i) { return suits().stream().filter(s -> s.pieces.contains(i)).findFirst().orElse(null); }

    /** Best match for a loosely written name, or null. */
    static <T> T match(Collection<T> all, java.util.function.Function<T, String> name, String query) {
        Set<String> q = new HashSet<>(Guides.words(query));
        q.removeAll(Set.of("suit", "power", "ability", "armor", "armour", "pak", "kracht"));
        T best = null;
        double top = 0;
        for (T t : all) {
            Set<String> n = new HashSet<>(Guides.words(name.apply(t)));
            if (n.isEmpty() || q.isEmpty()) continue;
            long both = q.stream().filter(w -> n.stream().anyMatch(x -> x.equals(w) || w.length() > 3 && (x.startsWith(w) || w.startsWith(x) && x.length() > 3))).count();
            double s = both == 0 ? 0 : (double) both / q.size() + 0.2 * both / n.size();
            if (s > top) { top = s; best = t; }
        }
        return top >= 0.6 ? best : null;
    }
}
