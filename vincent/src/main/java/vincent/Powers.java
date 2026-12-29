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

    /** Abilities whose files show that they hurt others, or that they change the terrain. Filled in the background. */
    static volatile Set<String> harmful = Set.of(), destructive = Set.of();

    /**
     * @param key   power id and ability id, the same in every world
     * @param skill has a cooldown or costs energy, so it is an action rather than a setting
     * @param chat  the words that trigger it, for powers that listen to chat
     */
    record Power(String key, String id, String name, String about, String type, Press press, boolean on, boolean cooling, boolean emptyHand, double range, boolean skill, String chat, Object handle) {
        private static final java.util.regex.Pattern NOT = java.util.regex.Pattern.compile("\\b(mode|menu|trail|wheel|mask|helmet|night vision|x-?ray|sound|select|change|swap|switch|open|close|toggle|summon suit|equip|unequip|enable|disable|heal|shield|barrier|forcefield|flight|fly|hover|size|shrink|grow|skin|costume|model|color|colour|upgrade|remove|cancel|stop|detransform|revert|return|teleport|recall|repair|reload|unload|increase|decrease|stat|setting|choose|emote|pose|taunt|quote|spawn point|store|inventory|zoom|scan|dodge|dash|leap|jump|block|blocking|parry|grab|pick up|activation|activate suit|install|implant|awareness|sense|(?<!heat |laser |fire |freeze |ice )vision|aim|steer|climb|swing|zip|perch|hack|invite|summon (?!.*(storm|lightning|meteor|fire))\\w+|transform|detach|attach|deploy|charge|unlock|buy|learn|speed|invisib\\w*|intangib\\w*|phas\\w*|wall.?crawl\\w*|glid\\w*)\\b"),
            ATTACK = java.util.regex.Pattern.compile("blast|beam|laser|heat vision|missile|rocket|fire|flame|shoot|shot|repulsor|lightning|thunder|bolt|strike|slam|smash|attack|punch|kick|explo|throw|freeze|\\bray\\b|cannon|burst|barrage|pulse|scream|quake|slash|cut|spear|arrow|blade|gun|grenade|bomb|kunai|shuriken|rasengan|chidori|kamehameha|wave|orb|storm|crush|impale|drain|bind|web");

        private String text() { return (name + " " + id.replace('_', ' ')).toLowerCase(Locale.ROOT); }
        boolean flight() { return text().matches(".*\\b(flight|fly|hover|levitat\\w*|jet\\w*|thrusters?|glid\\w*)\\b.*") && !text().matches(".*(speed|mode|trail|boost|stat).*"); }
        boolean transformation() { return (name + " " + about + " " + id).toLowerCase(Locale.ROOT).matches(".*(transform|suit up|enable.armou?r|equip.*(suit|armou?r)|deploy.*(suit|armou?r)|nano.?suit|awaken|form\\b|call.*(suit|armou?r)|morph).*") && !name.toLowerCase(Locale.ROOT).matches(".*(detransform|remove|disable|revert|cancel|storm|platform|perform).*"); }
        boolean destroys() { return destructive.contains(key) || text().matches(".*(nuke|meteor|supernova|black hole|crater|quake|ultimate|cataclysm|apocalyp|annihil|destruction|explo).*"); }

        /** How promising this is in a fight: experience first, then the add-on's own files, then the name. 0 = leave it. */
        double attack() {
            Library.Effect e = VincentMod.brain.library.effects().get(key);
            if (e != null && e.uses >= 2) return e.damage / e.uses > 0.4 ? 10 + Math.min(20, e.damage / e.uses) : 0;
            if (NOT.matcher(text()).find()) return 0;
            if (harmful.contains(key)) return 7;
            if (type.matches("EnergyBeamAbility|EnergyBlastAbility|ProjectileAbility")) return 7;
            if (ATTACK.matcher(text()).find()) return 5;
            // Unknown technique: worth trying out twice, after that experience decides.
            return skill && !transformation() ? 1.5 : 0;
        }
        boolean offensive() { return attack() >= 5; }
        /** Named after an attack but only a switch: some add-ons let you pick an attack first, after which the real one gets its key. */
        boolean picksAttack() {
            String n = name.toLowerCase(Locale.ROOT);
            return press != Press.HOLD && attack() < 5 && ATTACK.matcher(n).find() && !NOT.matcher(n).find();
        }
        String how() { return chat != null ? "say \"" + chat + "\"" : switch (press) { case ONCE -> "press"; case TIMED -> "timed"; case TOGGLE -> on ? "switched on" : "switch"; case HOLD -> "hold"; }; }
    }

    record Suit(String id, String name, List<Item> pieces) {}

    static final boolean ON = ModList.get().isLoaded("palladium");

    /** Powers with a key, unlocked right now. */
    static List<Power> usable(LivingEntity e) { return ON ? Hero.usable(e) : List.of(); }
    static void press(LivingEntity e, Power p, boolean down) { if (ON) Hero.press(e, p, down); }
    static List<String> locked(LivingEntity e) { return ON ? Hero.locked(e) : List.of(); }
    /** Drop all superpowers. */
    static void reset(Vincent v) { if (ON) Hero.reset(v); }
    static boolean canFly(Vincent v) { return ON && Hero.canFly(v); }
    static boolean flying(LivingEntity e) { return ON && Hero.flying(e); }
    static void fly(Vincent v, boolean on) { if (ON) Hero.fly(v, on); }
    static void steer(Vincent v, boolean forward, boolean up) { if (ON) Hero.steer(v, forward, up); }
    /** Buy whatever power upgrades are affordable; returns the name of the one bought. */
    static String upgrade(Vincent v) { return ON ? Hero.upgrade(v) : null; }
    static List<Suit> suits() { return ON ? Hero.suits() : List.of(); }
    /** Read all power files and functions to find out what they do. Slow, so call it in the background. */
    static void study(net.minecraft.server.MinecraftServer s) { if (ON) Hero.study(s); }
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
