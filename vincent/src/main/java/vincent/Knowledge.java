package vincent;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/** What the installed game (vanilla and mods alike) says about where items come from and how to make them. */
public final class Knowledge {
    enum Kind { CRAFT2, CRAFT3, SMELT, MACHINE }

    record Rec(Item out, int count, List<Ingredient> in, Kind kind, String type, Recipe<?> recipe) {}

    final Map<Item, List<Block>> sources = new HashMap<>();
    final Map<Item, List<EntityType<?>>> mobs = new HashMap<>();
    final Map<Item, List<Rec>> recipes = new HashMap<>();
    final Map<Item, List<Rec>> machines = new HashMap<>();
    volatile Map<Item, Double> cost = Map.of();
    private final Map<Item, Double> base = new HashMap<>();
    private final Iterator<Block> blocks = List.copyOf(BuiltInRegistries.BLOCK.stream().toList()).iterator();
    private final Iterator<EntityType<?>> types = BuiltInRegistries.ENTITY_TYPE.stream().toList().iterator();
    private boolean started;
    private volatile boolean ready;

    boolean ready() { return ready; }

    /** Loot tables have to be rolled on the server thread, so this works through them a few milliseconds per tick. */
    void tick(MinecraftServer server) {
        if (started) return;
        ServerLevel l = server.overworld();
        long end = System.nanoTime() + 4_000_000L;
        while (System.nanoTime() < end) {
            if (blocks.hasNext()) rollBlock(l, blocks.next());
            else if (types.hasNext()) rollMob(l, types.next());
            else {
                started = true;
                var all = List.copyOf(server.getRecipeManager().getRecipes());
                var access = server.registryAccess();
                CompletableFuture.runAsync(() -> {
                    try { loadRecipes(all, access); solve(); }
                    catch (Exception e) { VincentMod.LOG.error("Could not work out recipe costs", e); }
                    ready = true;
                    VincentMod.LOG.info("Vincent knows {} recipes, {} block drops, {} mob drops", recipes.size(), sources.size(), mobs.size());
                }, VincentMod.POOL);
                return;
            }
        }
    }

    private static BlockState ripe(Block b) { return b instanceof CropBlock c ? c.getStateForAge(c.getMaxAge()) : b.defaultBlockState(); }

    static boolean mature(BlockState s) { return !(s.getBlock() instanceof CropBlock c) || c.isMaxAge(s); }

    private void rollBlock(ServerLevel l, Block b) {
        if (b.defaultBlockState().isAir() || b instanceof LiquidBlock || b.defaultDestroyTime() < 0) return;
        try {
            BlockState s = ripe(b);
            LootParams.Builder p = new LootParams.Builder(l).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).withParameter(LootContextParams.TOOL, new ItemStack(Items.NETHERITE_PICKAXE));
            Set<Item> got = new HashSet<>();
            for (int i = 0; i < 10; i++) for (ItemStack d : s.getDrops(p)) if (!d.isEmpty()) got.add(d.getItem());
            for (Item i : got) sources.computeIfAbsent(i, k -> new ArrayList<>()).add(b);
        } catch (Exception | LinkageError ignored) {}
    }

    private void rollMob(ServerLevel l, EntityType<?> t) {
        if (t.getCategory() == MobCategory.MISC || t == EntityType.ENDER_DRAGON || t == EntityType.WITHER || t == EntityType.WARDEN) return;
        try {
            Entity e = t.create(l);
            if (!(e instanceof Mob m)) return;
            var table = l.getServer().getLootData().getLootTable(m.getLootTable());
            LootParams p = new LootParams.Builder(l).withParameter(LootContextParams.THIS_ENTITY, m).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.DAMAGE_SOURCE, l.damageSources().generic()).create(LootContextParamSets.ENTITY);
            Set<Item> got = new HashSet<>();
            for (int i = 0; i < 12; i++) for (ItemStack d : table.getRandomItems(p)) if (!d.isEmpty()) got.add(d.getItem());
            for (Item i : got) mobs.computeIfAbsent(i, k -> new ArrayList<>()).add(t);
            e.discard();
        } catch (Exception | LinkageError ignored) {}
    }

    private void loadRecipes(Collection<Recipe<?>> all, net.minecraft.core.RegistryAccess access) {
        for (Recipe<?> r : all) {
            try {
                if (Powers.tailoring(r)) {
                    List<Ingredient> parts = r.getIngredients().stream().filter(i -> !i.isEmpty()).toList();
                    for (ItemStack s : Powers.tailored(r)) machines.computeIfAbsent(s.getItem(), x -> new ArrayList<>()).add(new Rec(s.getItem(), 1, parts, Kind.MACHINE, "palladium:tailoring", r));
                    continue;
                }
                // Create and others mark all their machine recipes as special; that only matters for crafting.
                if (r instanceof CraftingRecipe && r.isSpecial()) continue;
                ItemStack out = r.getResultItem(access);
                if (out == null || out.isEmpty()) continue;
                List<Ingredient> in = r.getIngredients().stream().filter(i -> !i.isEmpty()).toList();
                if (in.isEmpty()) continue;
                // Melting down tools and armor is recycling, not a way to make something.
                if (r instanceof AbstractCookingRecipe && in.get(0).getItems().length > 0 && in.get(0).getItems()[0].isDamageableItem()) continue;
                Kind k = r instanceof CraftingRecipe c ? c.canCraftInDimensions(2, 2) ? Kind.CRAFT2 : Kind.CRAFT3 : r.getType() == RecipeType.SMELTING ? Kind.SMELT : Kind.MACHINE;
                Rec rec = new Rec(out.getItem(), out.getCount(), in, k, String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(r.getType())), r);
                if (k == Kind.MACHINE && rec.type.startsWith("minecraft:")) continue;
                (k == Kind.MACHINE ? machines : recipes).computeIfAbsent(out.getItem(), x -> new ArrayList<>()).add(rec);
            } catch (Exception | LinkageError ignored) {}
        }
    }

    /** Relax recipe costs until stable: the cheapest way to get each item, in rough "effort". */
    private void solve() {
        sources.forEach((i, bs) -> bs.stream().filter(b -> usable(i, b)).mapToDouble(Knowledge::effort).min().ifPresent(d -> base.put(i, d)));
        mobs.forEach((i, ts) -> base.merge(i, ts.stream().anyMatch(t -> t.getCategory() == MobCategory.CREATURE) ? 15.0 : 60.0, Math::min));
        Map<Item, Double> c = new HashMap<>(base);
        for (int round = 0; round < 25; round++) {
            boolean changed = false;
            for (var set : List.of(recipes, machines)) for (List<Rec> l : set.values()) for (Rec r : l) {
                // Machines have to be built first, so prefer doing things by hand.
                double sum = r.kind == Kind.SMELT ? 3 : r.kind == Kind.MACHINE ? 60 : 1;
                for (Ingredient i : r.in) {
                    double m = 1e9;
                    for (ItemStack s : i.getItems()) m = Math.min(m, c.getOrDefault(s.getItem(), 1e9));
                    sum += m;
                }
                sum /= r.count;
                if (sum < 1e8 && sum < c.getOrDefault(r.out, 1e9) - 1e-6) { c.put(r.out, sum); changed = true; }
            }
            if (!changed) break;
        }
        cost = c;
    }

    /** Whether breaking b in the wild is a sensible way to get i (so not: dismantling someone's furnace). */
    boolean usable(Item i, Block b) {
        BlockState s = b.defaultBlockState();
        if (b == Blocks.COBBLESTONE || b == Blocks.COBBLED_DEEPSLATE || b instanceof EntityBlock || s.is(BlockTags.WOOL) || s.is(Tags.Blocks.STORAGE_BLOCKS)) return false;
        if (Bot.natural(s) || s.is(BlockTags.LOGS)) return !(b.asItem() == i && s.is(BlockTags.LOGS) && name(i).startsWith("stripped"));
        return !recipes.containsKey(b.asItem());
    }

    static double effort(Block b) {
        BlockState s = b.defaultBlockState();
        String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
        double e = s.is(BlockTags.LOGS) ? 3 : s.is(BlockTags.DIRT) || s.is(Tags.Blocks.STONE) || s.is(Tags.Blocks.SAND) || s.is(Tags.Blocks.GRAVEL) ? 2
            : s.is(Tags.Blocks.ORES) ? n.contains("coal") || n.contains("copper") ? 12 : n.contains("iron") ? 25 : n.contains("diamond") || n.contains("emerald") ? 150 : 60
            : s.is(BlockTags.FLOWERS) || s.is(BlockTags.LEAVES) || b instanceof BushBlock ? 8 : Bot.natural(s) ? 5 : 40;
        if (s.is(BlockTags.NEEDS_IRON_TOOL)) e += 80;
        if (s.is(BlockTags.NEEDS_DIAMOND_TOOL)) e += 250;
        if (n.contains("nether") || n.contains("crimson") || n.contains("warped") || n.contains("end_") || n.contains("ancient") || n.contains("soul")) e += 300;
        return e;
    }

    double costOf(Item i) { return cost.getOrDefault(i, 1e9); }

    double sourceCost(Item i) { return base.getOrDefault(i, 1e9); }

    // ---- names ----

    static String name(Item i) { return BuiltInRegistries.ITEM.getKey(i).getPath().replace('_', ' ').replace('/', ' '); }

    private static final Map<String, String> ALIAS = Map.ofEntries(Map.entry("wood", "oak log"), Map.entry("logs", "oak log"), Map.entry("log", "oak log"), Map.entry("stone", "cobblestone"),
        Map.entry("cobble", "cobblestone"), Map.entry("iron", "iron ingot"), Map.entry("gold", "gold ingot"), Map.entry("copper", "copper ingot"), Map.entry("diamonds", "diamond"), Map.entry("planks", "oak planks"),
        Map.entry("workbench", "crafting table"), Map.entry("bed", "white bed"), Map.entry("wool", "white wool"), Map.entry("steak", "cooked beef"), Map.entry("lapis", "lapis lazuli"), Map.entry("pickaxe", "iron pickaxe"),
        Map.entry("sword", "iron sword"), Map.entry("axe", "iron axe"), Map.entry("hout", "oak log"), Map.entry("steen", "cobblestone"), Map.entry("ijzer", "iron ingot"), Map.entry("goud", "gold ingot"), Map.entry("diamant", "diamond"), Map.entry("diamanten", "diamond"), Map.entry("kolen", "coal"));

    /** Find the item someone means by a loose name such as "iron", "torches" or "create:shaft". */
    static Item find(String text) {
        if (text == null) return null;
        String q = text.toLowerCase(Locale.ROOT).trim().replace('_', ' ');
        if (q.contains(":")) {
            ResourceLocation id = ResourceLocation.tryParse(text.toLowerCase(Locale.ROOT).trim().replace(' ', '_'));
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) return BuiltInRegistries.ITEM.get(id);
            q = q.substring(q.indexOf(':') + 1);
        }
        q = q.replaceAll("^(some|a|an|the|more|few|een|wat) ", "").trim();
        q = ALIAS.getOrDefault(q, q);
        if (q.isEmpty() || q.equals("air")) return null;
        Item best = null;
        double top = 0;
        for (Item i : BuiltInRegistries.ITEM) {
            if (i == Items.AIR || i instanceof GameMasterBlockItem || i instanceof SpawnEggItem || i == Items.LIGHT || i == Items.BARRIER || i == Items.BEDROCK || i == Items.STRUCTURE_VOID || i == Items.DEBUG_STICK) continue;
            String n = name(i);
            double s = n.equals(q) ? 100 : singular(n).equals(singular(q)) ? 95 : 0;
            if (s == 0) {
                Set<String> a = new HashSet<>(List.of(singular(q).split(" "))), b = new HashSet<>(List.of(singular(n).split(" ")));
                int both = 0;
                for (String w : a) if (b.contains(w)) both++;
                if (both == a.size()) s = 60.0 * a.size() / b.size() + 20;
            }
            if (s > 0 && BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("minecraft")) s += 2;
            if (s > top) { top = s; best = i; }
        }
        return top >= 40 ? best : null;
    }

    private static String singular(String s) {
        StringJoiner j = new StringJoiner(" ");
        for (String w : s.split(" ")) j.add(w.length() > 3 && w.endsWith("ches") ? w.substring(0, w.length() - 2) : w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w);
        return j.toString();
    }

    /** Human readable ways to get an item, used for chat and for explaining modded machines. */
    String howTo(Item i) {
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (var m : List.of(recipes, machines)) for (Rec r : m.getOrDefault(i, List.of())) {
            if (n++ >= 3) break;
            Map<String, Integer> need = new LinkedHashMap<>();
            for (Ingredient g : r.in) if (g.getItems().length > 0) need.merge(name(g.getItems()[0].getItem()), 1, Integer::sum);
            StringJoiner j = new StringJoiner(" + ");
            need.forEach((k, c) -> j.add(c + " " + k));
            b.append(name(i)).append(" is made by ").append(r.kind == Kind.SMELT ? "smelting" : r.kind == Kind.MACHINE ? "a " + Machines.wanted(r.type) : "crafting").append(" from ").append(j).append(". ");
        }
        List<Block> s = sources.getOrDefault(i, List.of());
        if (n == 0 && !s.isEmpty()) b.append(name(i)).append(" drops from ").append(BuiltInRegistries.BLOCK.getKey(s.get(0)).getPath().replace('_', ' ')).append(". ");
        if (n == 0 && mobs.containsKey(i)) b.append(name(i)).append(" drops from ").append(BuiltInRegistries.ENTITY_TYPE.getKey(mobs.get(i).get(0)).getPath().replace('_', ' ')).append(". ");
        return b.toString();
    }
}
