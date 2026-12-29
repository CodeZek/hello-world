package vincent;

import com.google.gson.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.threetag.palladium.condition.*;
import net.threetag.palladium.entity.*;
import net.threetag.palladium.item.SuitSet;
import net.threetag.palladium.item.recipe.*;
import net.threetag.palladium.power.*;
import net.threetag.palladium.power.ability.*;
import net.threetag.palladium.util.property.PalladiumProperties;

import java.util.*;

/** The only class that talks to Palladium. It does on the server what a player's key presses would do there. */
final class Hero {
    static List<Powers.Power> usable(LivingEntity e) {
        List<Powers.Power> l = new ArrayList<>();
        for (AbilityInstance a : AbilityUtil.getInstances(e)) {
            AbilityConfiguration c = a.getConfiguration();
            if (!a.isUnlocked() || c.getAbility() instanceof AbilityWheelAbility) continue;
            boolean wheel = false;
            ChatMessageCondition chat = null;
            int cooldown = 0;
            for (Condition x : c.getEnablingConditions()) {
                if (x instanceof AbilityWheelCondition w) { wheel = true; cooldown = Math.max(cooldown, w.cooldown); }
                else if (x instanceof ChatMessageCondition m) { chat = m; cooldown = Math.max(cooldown, m.cooldown); }
                else if (x instanceof KeyCondition k) cooldown = Math.max(cooldown, k.cooldown);
            }
            if (!c.needsKey() && !wheel && chat == null) continue;
            Powers.Press p = chat != null ? chat instanceof ChatToggleCondition ? Powers.Press.TOGGLE : Powers.Press.ONCE : wheel ? Powers.Press.ONCE
                : switch (c.getKeyPressType()) { case ACTION -> Powers.Press.ONCE; case ACTIVATION -> Powers.Press.TIMED; case TOGGLE -> Powers.Press.TOGGLE; case HOLD -> Powers.Press.HOLD; };
            boolean cooling = p == Powers.Press.HOLD || p == Powers.Press.TOGGLE ? a.maxCooldown > 0 && a.isOnCooldown() && a.cooldown < a.maxCooldown / 4 : a.cooldown > 0;
            double range = a.getPropertyByName("max_distance") instanceof Number n ? n.doubleValue() : 14;
            l.add(new Powers.Power(a.getReference().powerId() + "/" + c.getId(), c.getId(), title(c), about(c), c.getAbility().getClass().getSimpleName(), p, a.isEnabled(), cooling, c.needsEmptyHand(), range,
                cooldown > 0 || !c.getEnergyBarUsages().isEmpty(), chat == null ? null : chat.chatMessage, a));
        }
        return l;
    }

    private static String title(AbilityConfiguration c) {
        var t = c.getPropertyManager().get(Ability.TITLE);
        String s = t == null ? "" : Guides.clean(t.getString());
        // Untranslated keys such as "ability.pack.hero.fire_punch": keep the telling end.
        if (s.matches("[a-z0-9_]+(\\.[a-z0-9_-]+)+")) { String[] p = s.replaceFirst("\\.(name|title|short|name\\.short)$", "").split("\\."); s = p[p.length - 1].matches("\\d+") && p.length > 1 ? p[p.length - 2] + " " + p[p.length - 1] : p[p.length - 1]; }
        return (s.isBlank() || s.equals("null") ? c.getId() : s).replace('_', ' ');
    }

    private static String about(AbilityConfiguration c) {
        AbilityDescription d = c.getPropertyManager().get(Ability.DESCRIPTION);
        String s = d == null || d.get(true) == null ? "" : Guides.clean(d.get(true).getString());
        return s.equals("null") || s.matches("[a-z0-9_]+(\\.[a-z0-9_-]+)+") ? "" : s;
    }

    static Set<String> ids(MinecraftServer s) { Set<String> l = new TreeSet<>(); for (Power p : PowerManager.getInstance(s.overworld()).getPowers()) if (p.getAbilities().stream().anyMatch(AbilityConfiguration::needsKey)) l.add(p.getId().toString()); return l; }
    /** Names of powers with a key that he has but cannot use yet. */
    static List<String> locked(LivingEntity e) { return AbilityUtil.getInstances(e).stream().filter(a -> !a.isUnlocked() && (a.getConfiguration().needsKey() || a.getConfiguration().isBuyable())).map(a -> title(a.getConfiguration())).distinct().toList(); }
    static void reset(LivingEntity e) { SuperpowerUtil.removeAllSuperpowers(e); }
    static void grant(LivingEntity e, String id) { SuperpowerUtil.setSuperpower(e, new ResourceLocation(id)); }

    static void press(LivingEntity e, Powers.Power p, boolean down) {
        AbilityInstance a = (AbilityInstance) p.handle();
        if (!a.isUnlocked()) return;
        if (p.chat() == null) { a.keyPressed(e, down); return; }
        if (!down) return;
        if (e == VincentMod.vincent) VincentMod.brain.shout(p.chat());
        for (Condition x : a.getConfiguration().getEnablingConditions()) if (x instanceof ChatMessageCondition m) m.onChat(e, a);
    }

    // ---- what do powers do ----

    private static final java.util.regex.Pattern HURTS = java.util.regex.Pattern.compile("(^|\\s|\")(damage @|effect give @e|summon (minecraft:)?(fireball|small_fireball|lightning_bolt|tnt|wither_skull|arrow|spectral_arrow|dragon_fireball|evoker_fangs)|summon palladium:custom_projectile|kill @e)"),
        BREAKS = java.util.regex.Pattern.compile("(^|\\s|\")(fill [~^\\d]|setblock [~^\\d]|summon (minecraft:)?tnt|summon (minecraft:)?(fireball|dragon_fireball))|\"explosion|block_damage"),
        CALLS = java.util.regex.Pattern.compile("function (#?[a-z0-9_.:/-]+)");

    static void study(MinecraftServer server) {
        var rm = server.getResourceManager();
        Map<String, String> fn = new HashMap<>();
        rm.listResources("functions", x -> x.getPath().endsWith(".mcfunction")).forEach((id, r) -> {
            try (var in = r.openAsReader()) {
                StringBuilder b = new StringBuilder();
                for (String l; (l = in.readLine()) != null; ) if (!l.startsWith("#")) b.append(l).append('\n');
                fn.put(id.getNamespace() + ":" + id.getPath().replaceFirst("^functions/", "").replaceFirst("\\.mcfunction$", ""), b.toString());
            } catch (Exception ignored) {}
        });
        Set<String> hurts = spread(fn, HURTS), breaks = spread(fn, BREAKS), h = new HashSet<>(), d = new HashSet<>();
        rm.listResources("palladium/powers", x -> x.getPath().endsWith(".json")).forEach((id, r) -> {
            try (var in = r.openAsReader()) {
                JsonObject all = JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("abilities");
                String power = id.getNamespace() + ":" + id.getPath().replaceFirst("^palladium/powers/", "").replaceFirst("\\.json$", "");
                Set<String> hitting = new HashSet<>();
                if (all == null) return;
                // Often the key only starts a timer and another ability, waiting for it, does the damage.
                for (int round = 0; round < 3; round++) for (var a : all.entrySet()) {
                    String s = a.getValue().toString();
                    boolean hit = s.matches("(?s).*\"type\":\"palladium:(energy_beam|energy_blast|projectile)\".*") || HURTS.matcher(s).find() || calls(s, hurts);
                    if (hit) hitting.add(a.getKey());
                    if (hitting.contains(a.getKey())) for (String o : all.keySet()) if (s.contains("\"ability\":\"" + o + "\"") && !o.equals(a.getKey())) hitting.add(o);
                    if (BREAKS.matcher(s).find() || calls(s, breaks)) d.add(power + "/" + a.getKey());
                }
                hitting.forEach(a -> h.add(power + "/" + a));
            } catch (Exception ignored) {}
        });
        Powers.harmful = h;
        Powers.destructive = d;
        VincentMod.LOG.info("Vincent studied {} functions: {} abilities hurt others, {} change the terrain", fn.size(), h.size(), d.size());
    }

    private static boolean calls(String s, Set<String> functions) {
        var m = CALLS.matcher(s);
        while (m.find()) if (functions.contains(m.group(1))) return true;
        return false;
    }

    /** Functions that match, directly or through the functions they call. */
    private static Set<String> spread(Map<String, String> fn, java.util.regex.Pattern p) {
        Set<String> out = new HashSet<>();
        fn.forEach((k, s) -> { if (p.matcher(s).find()) out.add(k); });
        for (boolean more = true; more; ) {
            more = false;
            for (var e : fn.entrySet()) if (!out.contains(e.getKey()) && calls(e.getValue(), out)) { out.add(e.getKey()); more = true; }
        }
        return out;
    }

    private static FlightHandler flight(LivingEntity e) { return e instanceof PalladiumPlayerExtension x ? x.palladium$getFlightHandler() : null; }

    static boolean canFly(Vincent v) { return FlightHandler.getAvailableFlightType(v).isNotNull(); }

    static boolean flying(LivingEntity e) { FlightHandler f = flight(e); return f != null && f.getFlightType().isNotNull(); }

    static void fly(Vincent v, boolean on) {
        FlightHandler f = flight(v);
        if (f == null) return;
        f.setFlightType(on ? FlightHandler.getAvailableFlightType(v) : FlightHandler.FlightType.NONE);
        try { // tell the client; done by reflection because the message base class lives in a separate library
            Object msg = Class.forName("net.threetag.palladium.network.SyncFlightStateMessage").getConstructor(int.class, boolean.class).newInstance(v.getId(), on);
            msg.getClass().getMethod("sendToTracking", net.minecraft.world.entity.Entity.class).invoke(msg, v);
        } catch (ReflectiveOperationException e) { VincentMod.LOG.debug("Could not sync flight", e); }
        if (!on) steer(v, false, false);
    }

    static void steer(Vincent v, boolean forward, boolean up) {
        if (PalladiumProperties.FORWARD_KEY_DOWN.get(v) != forward) PalladiumProperties.FORWARD_KEY_DOWN.set(v, forward);
        if (PalladiumProperties.JUMP_KEY_DOWN.get(v) != up) PalladiumProperties.JUMP_KEY_DOWN.set(v, up);
    }

    static String upgrade(Vincent v) {
        AbilityInstance best = null;
        int top = -1;
        for (AbilityInstance a : AbilityUtil.getInstances(v)) {
            BuyableCondition c = a.getConfiguration().findBuyCondition();
            if (c == null || a.isUnlocked() || a.getProperty(BuyableCondition.BOUGHT) || !c.isAvailable(v)) continue;
            String name = (title(a.getConfiguration()) + " " + a.getConfiguration().getId()).toLowerCase(Locale.ROOT);
            if (name.matches(".*(configure|hud|setting).*") || !Ability.findParentsWithinHolder(a.getConfiguration(), a.getHolder()).stream().allMatch(AbilityInstance::isUnlocked)) continue;
            // Useful things first: flying, then attacks, then the rest.
            int worth = name.matches(".*(flight|fly).*") ? 3 : name.matches(".*(heat|beam|blast|laser|strength|punch|shot).*") ? 2 : 1;
            if (worth > top) { top = worth; best = a; }
        }
        if (best == null) return null;
        best.getConfiguration().findBuyCondition().buy(v, best);
        return title(best.getConfiguration());
    }

    private static List<Powers.Suit> suits;

    static List<Powers.Suit> suits() {
        if (suits == null) {
            suits = new ArrayList<>();
            for (SuitSet s : new LinkedHashSet<>(SuitSet.ITEM_SUIT_SET_LOOK_UP.values())) {
                List<Item> l = new ArrayList<>();
                for (Item i : new Item[]{s.getHelmet(), s.getChestplate(), s.getLeggings(), s.getBoots()}) if (i != null) l.add(i);
                if (l.isEmpty()) continue;
                String id = s.getDescriptionId().replaceFirst("^suitset\\.", ""), name = net.minecraft.network.chat.Component.translatable(s.getDescriptionId()).getString();
                suits.add(new Powers.Suit(id, (name.equals(s.getDescriptionId()) ? "" : name + " ") + id.replaceFirst("^[^.]*\\.", "").replaceAll("[._]", " "), l));
            }
        }
        return suits;
    }

    // ---- crafting suits ----

    static boolean tailoring(Recipe<?> r) { return r instanceof TailoringRecipe; }

    static List<ItemStack> tailored(Recipe<?> r) { return ((TailoringRecipe) r).getResults().values().stream().filter(s -> !s.isEmpty()).toList(); }

    static Task tailor(Bot b, Recipe<?> r) { return new Tailor(b, (TailoringRecipe) r); }

    private static final class Tailor extends Task.AtStation {
        private final TailoringRecipe r;
        private boolean done;
        private int wait;
        Tailor(Bot b, TailoringRecipe r) {
            super(b, s -> BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString().equals("palladium:tailoring_bench"), BuiltInRegistries.ITEM.get(new ResourceLocation("palladium", "tailoring_bench")));
            this.r = r;
        }
        protected int tick() {
            if (done) return pack();
            if (r.requiresUnlocking() && !v.getRecipeBook().contains(r)) return fail("I haven't unlocked the pattern for that suit yet");
            if (b.inv.count(r.getToolIngredient()) == 0) return need(r.getToolIngredient(), 1);
            for (SizedIngredient i : r.getSizedIngredients()) if (b.inv.count(i.ingredient()) < i.count()) return need(i.ingredient(), i.count());
            if (!arrive() || ++wait < 30) return 0;
            for (SizedIngredient i : r.getSizedIngredients()) for (int left = i.count(); left > 0; ) {
                ItemStack s = b.inv.take(i.ingredient(), left);
                if (s.isEmpty()) return fail("I ran out of materials");
                left -= s.getCount();
            }
            if (consumesTool()) b.inv.take(r.getToolIngredient(), 1);
            tailored(r).forEach(s -> b.inv.give(s.copy()));
            done = true;
            return 0;
        }
        /** Newer Palladium versions only. */
        private boolean consumesTool() {
            try { return (boolean) TailoringRecipe.class.getMethod("consumesTool").invoke(r); } catch (ReflectiveOperationException e) { return false; }
        }
        private int need(net.minecraft.world.item.crafting.Ingredient i, int n) {
            Item best = Arrays.stream(i.getItems()).map(ItemStack::getItem).min(Comparator.comparingDouble(x -> b.costHere(x, 0))).orElse(null);
            if (best == null || age > 24000) return fail("I can't get the materials");
            sub = new Task.Obtain(b, best, n);
            return 0;
        }
        public String describe() { return sub != null ? sub.describe() : "tailoring a suit"; }
    }

    // ---- knowledge ----

    /** One page per power with all its abilities, and pages that say which item or suit gives which power. */
    static List<Guides.Page> pages(MinecraftServer server) {
        List<Guides.Page> l = new ArrayList<>();
        PowerManager m = PowerManager.getInstance(server.overworld());
        if (m == null) return l;
        Map<String, String> from = new HashMap<>();
        for (String dir : List.of("palladium/item_powers", "palladium/suit_set_powers"))
            server.getResourceManager().listResources(dir, x -> x.getPath().endsWith(".json")).forEach((id, res) -> {
                try (var in = res.openAsReader()) {
                    JsonObject j = JsonParser.parseReader(in).getAsJsonObject();
                    String who = dir.contains("suit") ? "wearing the full suit " + strings(j.get("suit_set")) : "having " + strings(j.get("item")) + " in slot " + strings(j.get("slot"));
                    for (String p : strings(j.get("power")).split(", ")) from.merge(p, who.replace('_', ' '), (a, b) -> a + " or " + b);
                } catch (Exception ignored) {}
            });
        for (Power p : m.getPowers()) {
            StringBuilder keys = new StringBuilder(), passive = new StringBuilder();
            for (AbilityConfiguration c : p.getAbilities()) {
                boolean named = c.getPropertyManager().get(Ability.TITLE) != null;
                if (!named && !c.needsKey()) continue;
                String a = about(c);
                String how = c.needsKey() ? switch (c.getKeyPressType()) { case ACTION, ACTIVATION -> "press its key"; case TOGGLE -> "key switches it on and off"; case HOLD -> "hold its key"; } : "";
                (c.needsKey() ? keys : passive).append(title(c)).append(how.isEmpty() ? "" : " (" + how + ")").append(c.isBuyable() ? " [must be bought in the power screen]" : "").append(a.isEmpty() ? "" : ": " + a).append(". ");
            }
            String name = Guides.clean(p.getName().getString()), src = from.get(p.getId().toString());
            if (keys.length() + passive.length() == 0 && src == null) continue;
            Guides.add(l, p.getId().getNamespace(), name + " power", "The superpower " + name + " (Palladium, " + p.getId() + "). " + (src == null ? "" : "You get it by " + src + ". ")
                + (keys.length() == 0 ? "" : "Abilities to use: " + keys) + (passive.length() == 0 ? "" : "Always active: " + passive));
        }
        for (Powers.Suit s : suits()) {
            StringJoiner j = new StringJoiner(", ");
            s.pieces().forEach(i -> j.add(Knowledge.name(i)));
            Guides.add(l, s.id().split("\\.")[0], s.name() + " suit", "Superhero suit " + s.name() + ". Pieces: " + j + ". " + VincentMod.know.howTo(s.pieces().get(Math.min(1, s.pieces().size() - 1))));
        }
        return l;
    }

    private static String strings(JsonElement e) {
        if (e == null || e.isJsonNull()) return "?";
        if (e.isJsonPrimitive()) return e.getAsString();
        if (e.isJsonArray()) { StringJoiner j = new StringJoiner(", "); e.getAsJsonArray().forEach(x -> j.add(strings(x))); return j.toString(); }
        JsonObject o = e.getAsJsonObject();
        for (String k : List.of("item", "tag", "id", "power")) if (o.has(k)) return strings(o.get(k));
        return o.toString();
    }
}
