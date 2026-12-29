package vincent;

import com.google.gson.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.threetag.palladium.condition.BuyableCondition;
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
            if (!a.isUnlocked() || !c.needsKey()) continue;
            Powers.Press p = switch (c.getKeyPressType()) { case ACTION -> Powers.Press.ONCE; case ACTIVATION -> Powers.Press.TIMED; case TOGGLE -> Powers.Press.TOGGLE; case HOLD -> Powers.Press.HOLD; };
            boolean cooling = p == Powers.Press.HOLD || p == Powers.Press.TOGGLE ? a.maxCooldown > 0 && a.isOnCooldown() && a.cooldown < a.maxCooldown / 4 : a.cooldown > 0;
            double range = a.getPropertyByName("max_distance") instanceof Number n ? n.doubleValue() : 14;
            l.add(new Powers.Power(c.getId(), title(c), about(c), c.getAbility().getClass().getSimpleName(), p, a.isEnabled(), cooling, c.needsEmptyHand(), range, a));
        }
        return l;
    }

    private static String title(AbilityConfiguration c) {
        var t = c.getPropertyManager().get(Ability.TITLE);
        return t != null ? Guides.clean(t.getString()) : c.getId().replace('_', ' ');
    }

    private static String about(AbilityConfiguration c) {
        AbilityDescription d = c.getPropertyManager().get(Ability.DESCRIPTION);
        return d == null || d.get(true) == null ? "" : Guides.clean(d.get(true).getString());
    }

    static void press(LivingEntity e, Powers.Power p, boolean down) {
        AbilityInstance a = (AbilityInstance) p.handle();
        if (a.isUnlocked()) a.keyPressed(e, down);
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
        for (AbilityInstance a : AbilityUtil.getInstances(v)) {
            BuyableCondition c = a.getConfiguration().findBuyCondition();
            if (c == null || a.isUnlocked() || a.getProperty(BuyableCondition.BOUGHT) || !c.isAvailable(v)) continue;
            boolean ready = Ability.findParentsWithinHolder(a.getConfiguration(), a.getHolder()).stream().allMatch(AbilityInstance::isUnlocked);
            if (!ready) continue;
            c.buy(v, a);
            return title(a.getConfiguration());
        }
        return null;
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
