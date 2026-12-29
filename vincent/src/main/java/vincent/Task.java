package vincent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.*;
import java.util.function.Predicate;

/** A job that runs a little every tick: 0 = busy, 1 = done, -1 = failed (see {@link #why}). */
public abstract class Task {
    protected final Bot b;
    protected final Vincent v;
    protected Task sub;
    public String why = "";
    protected int age;

    Task(Bot b) { this.b = b; this.v = b.v; }

    public final int run() {
        age++;
        if (sub != null) {
            int r = sub.run();
            if (r == 0) return 0;
            Task s = sub;
            sub = null;
            b.nav.reset();
            return childDone(s, r > 0);
        }
        return tick();
    }

    protected abstract int tick();

    protected int childDone(Task child, boolean ok) { return ok ? 0 : fail(child.why); }

    protected int fail(String reason) { why = reason; return -1; }

    public String describe() { return sub != null ? sub.describe() : getClass().getSimpleName().toLowerCase(Locale.ROOT); }

    ServerLevel level() { return v.serverLevel(); }

    // ------------------------------------------------------------------ moving

    static final class Go extends Task {
        final Nav.Goal g;
        final boolean modify;
        Go(Bot b, Nav.Goal g, boolean modify) { super(b); this.g = g; this.modify = modify; }
        protected int tick() { int r = b.nav.go(g, modify); return r < 0 ? fail("I can't get there") : r; }
        public String describe() { return "walking"; }
    }

    static final class Follow extends Task {
        boolean busy;
        private Nav.Goal g;
        private BlockPos at;
        private int lost;
        Follow(Bot b) { super(b); }
        protected int tick() {
            ServerPlayer o = b.owner();
            if (o == null) { busy = false; return 0; }
            boolean other = o.level() != v.level();
            double d = other ? 999 : o.distanceTo(v);
            if (d > 60 || lost > 0 && d > 12) lost++; else lost = 0;
            if (lost > (other ? 60 : 200) && VincentMod.TELEPORT.get() && Bot.safeSpotNear(o.serverLevel(), o.blockPosition()) != null) { lost = 0; v.warpTo(o); return 0; }
            if (other) return 0;
            if (d < 4) { busy = false; b.lookAt(o.getEyePosition()); return 0; }
            busy = true;
            if (at == null || !at.closerThan(o.blockPosition(), d > 20 ? 6 : 2)) { at = o.blockPosition(); g = Nav.near(at, 2.5); }
            int r = b.nav.go(g, d > 10);
            if (r != 0) at = null;
            if (r < 0) lost += 40;
            return 0;
        }
    }

    /** Wander to fresh terrain. */
    static final class Explore extends Task {
        private final Nav.Goal g;
        Explore(Bot b, float heading) {
            super(b);
            BlockPos f = b.feet();
            int x = f.getX() + (int) (Math.cos(heading) * 40), z = f.getZ() + (int) (Math.sin(heading) * 40);
            g = new Nav.Goal() {
                public boolean at(BlockPos p) { return Math.abs(p.getX() - x) + Math.abs(p.getZ() - z) < 12 && level().canSeeSky(p.above()); }
                public double h(BlockPos p) {
                    double hx = Math.abs(p.getX() - x), hz = Math.abs(p.getZ() - z);
                    int top = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
                    return Math.max(0, Math.max(hx, hz) + .41 * Math.min(hx, hz) - 8) + Math.max(0, top - p.getY()) * 1.5;
                }
            };
        }
        protected int tick() { int r = b.nav.go(g, true); return r < 0 || age > 1200 ? fail("the terrain is blocked") : r; }
        public String describe() { return "exploring"; }
    }

    // ------------------------------------------------------------------ gathering

    static final class PickUp extends Task {
        private final Predicate<ItemStack> want;
        private final double r;
        private ItemEntity target;
        private Nav.Goal g;
        PickUp(Bot b, Predicate<ItemStack> want, double r) { super(b); this.want = want; this.r = r; }
        static ItemEntity find(Bot b, Predicate<ItemStack> want, double r) {
            return b.v.level().getEntitiesOfClass(ItemEntity.class, b.v.getBoundingBox().inflate(r, r / 2, r), e -> e.isAlive() && want.test(e.getItem()) && e.onGround())
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(b.v))).orElse(null);
        }
        protected int tick() {
            if (age > 160) return 1;
            if (target == null || !target.isAlive()) { target = find(b, want, r); g = null; if (target == null) return 1; }
            if (g == null || age % 40 == 0) g = Nav.near(target.blockPosition(), 0.1);
            int res = b.nav.go(g, true);
            if (res > 0) b.walk(target.getX(), target.getZ(), false);
            return res < 0 ? 1 : 0;
        }
        public String describe() { return "picking up items"; }
    }

    static final class MineBlock extends Task {
        final BlockPos p;
        private final Nav.Goal g;
        private boolean there;
        private int blocked;
        MineBlock(Bot b, BlockPos p) { super(b); this.p = p; g = Nav.reach(p); }
        protected int tick() {
            if (level().getBlockState(p).isAir()) return 1;
            if (age > 600) return fail("it took too long");
            if (!there || v.getEyePosition().distanceToSqr(Vec3.atCenterOf(p)) > 25) {
                int r = b.nav.go(g, true);
                if (r < 0) return fail("I can't reach it");
                if (r == 0) return 0;
                there = true;
            }
            BlockPos o = blocked < 6 ? b.obstacle(p) : null;
            int r = b.mine(o != null ? o : p);
            if (r > 0 && o != null) { blocked++; return 0; }
            return r < 0 ? fail("I can't break it") : r;
        }
        public String describe() { return "mining"; }
    }

    /** Collect `goal` of an item by breaking blocks, exploring or strip mining when nothing is in sight. */
    static final class Gather extends Task {
        private final Item item;
        private final int goal;
        private final Set<Block> blocks;
        private final Set<BlockPos> bad = new HashSet<>();
        private final boolean ore, common;
        private float heading;
        private int wander, before = -1, skipUntil;
        boolean anyWood;
        Gather(Bot b, Item item, int goal, Collection<Block> blocks) {
            super(b);
            this.item = item;
            this.goal = goal;
            this.blocks = new HashSet<>(blocks);
            ore = blocks.stream().anyMatch(x -> x.defaultBlockState().is(Tags.Blocks.ORES));
            common = blocks.stream().anyMatch(x -> x.defaultBlockState().is(Tags.Blocks.STONE) || x.defaultBlockState().is(BlockTags.DIRT));
            heading = v.getRandom().nextFloat() * 6.28f;
        }
        protected int tick() {
            if (age > skipUntil && PickUp.find(b, s -> s.is(item), 9) != null) { before = b.inv.count(item); sub = new PickUp(b, s -> s.is(item), 9); return 0; }
            if (b.inv.count(item) >= goal) return 1;
            if (age > 20 * 60 * 12) return fail("I searched for ages and didn't find enough " + Knowledge.name(item));
            if (b.inv.freeSlots() == 0 && b.inv.count(item) == 0) return fail("my inventory is full");
            BlockPos p = Finder.nearest(level(), b.feet(), s -> blocks.contains(s.getBlock()) && Knowledge.mature(s) && b.inv.canHarvest(s), ore ? 24 : 40, ore ? 14 : 20, this::ok);
            if (p != null) { sub = new MineBlock(b, p); return 0; }
            BlockState sample = blocks.iterator().next().defaultBlockState();
            if (!b.inv.canHarvest(sample) && blocks.stream().noneMatch(x -> b.inv.canHarvest(x.defaultBlockState()))) return fail("I don't have the right tool for " + Knowledge.name(item));
            if (ore) sub = new StripMine(b, blocks, bestY(), heading);
            else {
                if (++wander > 14) return fail("I couldn't find any " + Knowledge.name(item) + " around here");
                sub = new Explore(b, heading);
            }
            return 0;
        }
        private boolean ok(BlockPos p) {
            if (bad.contains(p)) return false;
            BlockState s = level().getBlockState(p);
            if (s.is(BlockTags.LOGS)) return tree(p);
            // Ore a few blocks into the wall counts as noticed, otherwise mining takes forever.
            return Finder.exposed(level(), p) || common && p.closerThan(b.feet(), 8) || ore && p.closerThan(b.feet(), 6);
        }
        /** Only logs with real leaves nearby, so log cabins survive. */
        private boolean tree(BlockPos p) {
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, 0, -2), p.offset(2, 7, 2))) {
                BlockState s = level().getBlockState(q);
                if (s.is(BlockTags.LEAVES) && !(s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT))) return true;
            }
            return false;
        }
        private int bestY() {
            String n = Knowledge.name(item) + blocks;
            int y = n.contains("diamond") || n.contains("redstone") ? -54 : n.contains("lapis") ? 0 : n.contains("gold") ? -16 : n.contains("coal") ? 45 : n.contains("copper") ? 48 : n.contains("iron") ? 16 : n.contains("emerald") ? 90 : 12;
            return Math.min(Math.max(y, level().getMinBuildHeight() + 8), Math.max(b.feet().getY(), y));
        }
        protected int childDone(Task c, boolean ok) {
            // Something lying where we cannot get it, such as on top of a tree: leave it for a while.
            if (c instanceof PickUp && b.inv.count(item) <= before) skipUntil = age + 600;
            if (c instanceof MineBlock m && !ok) { bad.add(m.p); if (bad.size() > 40) return fail("I keep getting stuck"); }
            if (c instanceof Explore && !ok) heading += 1.9f;
            if (c instanceof Explore && anyWood && Finder.nearest(level(), b.feet(), s -> s.is(BlockTags.LOGS) && !blocks.contains(s.getBlock()), 32, 16, this::tree) != null) { b.lookAround(); return fail(Obtain.OTHER_WOOD); }
            if (c instanceof StripMine && !ok && ++wander > 12) return fail(c.why);
            if (c instanceof StripMine && !ok) heading += 1.57f;
            return 0;
        }
        public String describe() { return sub instanceof StripMine || sub instanceof Explore ? sub.describe() + " for " + Knowledge.name(item) : "gathering " + Knowledge.name(item) + " " + b.inv.count(item) + "/" + goal; }
    }

    /** Dig a staircase to the right height and then a tunnel, stopping as soon as the wanted block becomes visible. */
    static final class StripMine extends Task {
        private final Set<Block> want;
        private final int y;
        private final Direction dir;
        private int steps;
        private Nav.Goal g;
        StripMine(Bot b, Set<Block> want, int y, float heading) {
            super(b);
            this.want = want;
            this.y = y;
            dir = Direction.fromYRot(Math.toDegrees(heading));
        }
        protected int tick() {
            if (g == null) {
                BlockPos f = b.feet();
                if (Finder.nearest(level(), f, s -> want.contains(s.getBlock()), 12, 6, p -> p.closerThan(f, 6) || Finder.exposed(level(), p)) != null || steps++ > 60) return 1;
                if (steps % 9 == 0 && level().getMaxLocalRawBrightness(f) < 6 && b.inv.count(Items.TORCH) > 0) b.placeAt(f, s -> s.is(Items.TORCH));
                int dy = f.getY() > y ? -1 : f.getY() < y - 4 ? 1 : 0;
                g = Nav.exact(f.relative(dir).above(dy));
            }
            int r = b.nav.go(g, true);
            if (r < 0) return fail("the tunnel got blocked");
            if (r > 0) g = null;
            return 0;
        }
        public String describe() { return "digging a mine at y " + b.feet().getY(); }
    }

    static final class Hunt extends Task {
        private final Set<EntityType<?>> types;
        private final Predicate<ItemStack> want;
        private final int goal;
        private final Set<Integer> skip = new HashSet<>();
        private LivingEntity prey;
        private int wander, chase;
        Hunt(Bot b, Collection<EntityType<?>> types, Predicate<ItemStack> want, int goal) { super(b); this.types = new HashSet<>(types); this.want = want; this.goal = goal; }
        protected int tick() {
            if (prey == null && PickUp.find(b, want, 10) != null) { sub = new PickUp(b, want, 10); return 0; }
            if (b.inv.count(want) >= goal) return 1;
            if (age > 20 * 60 * 5) return fail("I couldn't find enough animals");
            if (prey == null) {
                prey = v.level().getEntitiesOfClass(LivingEntity.class, v.getBoundingBox().inflate(40, 16, 40), e -> types.contains(e.getType()) && e.isAlive() && !skip.contains(e.getId()) && !e.isBaby()
                    && !e.hasCustomName() && !(e instanceof TamableAnimal t && t.isTame()) && !(e instanceof Mob m && m.isLeashed()) && !fenced(e)).stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(v))).orElse(null);
                chase = 0;
                if (prey == null) {
                    if (++wander > 8) return fail("there's nothing to hunt around here");
                    sub = new Explore(b, v.getRandom().nextFloat() * 6.28f);
                }
                return 0;
            }
            if (b.attack(prey)) prey = null;
            else if (++chase > 400 || b.cannotReach) { skip.add(prey.getId()); prey = null; }
            return 0;
        }
        /** Animals in a pen belong to the player. */
        private boolean fenced(LivingEntity e) { return Finder.nearest(level(), e.blockPosition(), s -> s.is(BlockTags.FENCES) || s.is(BlockTags.FENCE_GATES), 6, 2, p -> true) != null; }
        protected int childDone(Task c, boolean ok) { return 0; }
        public String describe() { return "hunting"; }
    }

    // ------------------------------------------------------------------ crafting

    /** Get `count` of an item in whatever way is cheapest: chests, crafting, smelting, mining or hunting. */
    static final class Obtain extends Task {
        /** Signals that another kind of wood turned up on the way, so the plan should be made again. */
        static final String OTHER_WOOD = "another kind of wood is closer";
        private static boolean wood(Item i) { ItemStack s = new ItemStack(i); return s.is(net.minecraft.tags.ItemTags.LOGS) || s.is(net.minecraft.tags.ItemTags.PLANKS); }
        final Item item;
        final int count;
        private final Set<Item> busy;
        private final Set<Object> failed = new HashSet<>();
        private int loops, retries;
        private String missing = "";
        private int rounds;
        private Object current;
        Obtain(Bot b, Item item, int count) { this(b, item, count, Set.of()); }
        private Obtain(Bot b, Item item, int count, Set<Item> parents) {
            super(b);
            this.item = item;
            this.count = Math.min(count, 256);
            busy = new HashSet<>(parents);
            busy.add(item);
        }
        protected int tick() {
            if (b.inv.count(item) >= count) return 1;
            if (!VincentMod.know.ready()) return 0;
            if (++loops > 60 || busy.size() > 14) return fail("it got too complicated");
            Knowledge k = VincentMod.know;
            if (VincentMod.CHESTS.get() && !failed.contains("chest")) {
                BlockPos c = Chest.with(b, s -> s.is(item), 24);
                if (c != null) { current = "chest"; sub = new Chest(b, c, s -> s.is(item), count - b.inv.count(item), true); return 0; }
            }
            Knowledge.Rec best = null;
            double top = 1e8;
            for (Knowledge.Rec r : k.recipes.getOrDefault(item, List.of())) {
                if (failed.contains(r)) continue;
                double c = cost(r);
                if (c < top) { top = c; best = r; }
            }
            List<Block> src = failed.contains("mine") ? List.of() : k.sources.getOrDefault(item, List.of()).stream().filter(x -> k.usable(item, x)).toList();
            double srcCost = src.isEmpty() ? 1e9 : src.stream().mapToDouble(Knowledge::effort).min().orElse(1e9);
            List<EntityType<?>> prey = failed.contains("hunt") ? List.of() : k.mobs.getOrDefault(item, List.of());
            if (best == null || top > srcCost && src.isEmpty()) for (Knowledge.Rec r : k.machines.getOrDefault(item, List.of())) {
                if (failed.contains(r)) continue;
                boolean suit = Powers.tailoring(r.recipe());
                if (!suit && Machines.find(b, r.type()) == null) { missing = "I need a " + Machines.wanted(r.type()) + " nearby to make " + Knowledge.name(item) + ", can you set one up?"; continue; }
                double c = cost(r);
                if (c < top) { top = c; best = r; }
            }
            if (best != null && top <= srcCost) return craft(best);
            if (!src.isEmpty()) {
                BlockState s = src.stream().min(Comparator.comparingDouble(Knowledge::effort)).get().defaultBlockState();
                if (!b.inv.canHarvest(s)) {
                    Item tool = toolFor(s);
                    if (tool == null || busy.contains(tool)) return fail("I don't have a tool that can mine " + Knowledge.name(item));
                    current = "mine";
                    sub = new Obtain(b, tool, 1, busy);
                    return 0;
                }
                current = "mine";
                int batch = s.is(BlockTags.LOGS) ? 5 : item == Items.COBBLESTONE ? 12 : 1;
                sub = new Gather(b, item, Math.max(count, b.inv.count(item) + batch), src);
                ((Gather) sub).anyWood = wood(item) && busy.stream().anyMatch(x -> !wood(x));
                return 0;
            }
            if (!prey.isEmpty()) { current = "hunt"; sub = new Hunt(b, prey, s -> s.is(item), count); return 0; }
            String how = k.howTo(item);
            if (!missing.isEmpty()) return fail(missing);
            if (!why.isEmpty()) return fail(why);
            return fail(how.isEmpty() ? "I have no idea how to get " + Knowledge.name(item) : "I can't do this by hand: " + how.trim());
        }

        private double cost(Knowledge.Rec r) {
            double sum = 1;
            for (Ingredient i : r.in()) {
                double m = 1e9;
                for (ItemStack s : i.getItems()) if (b.inv.count(s.getItem()) > 0 || !busy.contains(s.getItem()) && !circular(s.getItem())) m = Math.min(m, b.costHere(s.getItem(), 1));
                sum += m;
            }
            return sum / r.count();
        }

        /** True for things like nuggets, which can only be made from the very thing we are trying to get. */
        private boolean circular(Item i) {
            Knowledge k = VincentMod.know;
            if (k.sources.getOrDefault(i, List.of()).stream().anyMatch(x -> k.usable(i, x)) || k.mobs.containsKey(i)) return false;
            return k.recipes.getOrDefault(i, List.of()).stream().allMatch(r -> r.in().stream().anyMatch(g -> Arrays.stream(g.getItems()).allMatch(s -> busy.contains(s.getItem()))));
        }

        private static Item toolFor(BlockState s) {
            for (Item t : List.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.WOODEN_SHOVEL, Items.WOODEN_AXE, Items.STONE_AXE, Items.WOODEN_HOE, Items.SHEARS))
                if (new ItemStack(t).isCorrectToolForDrops(s)) return t;
            return null;
        }

        private int craft(Knowledge.Rec r) {
            current = r;
            if (Powers.tailoring(r.recipe())) { sub = Powers.tailor(b, r.recipe()); return 0; }
            int times = (count - b.inv.count(item) + r.count() - 1) / r.count();
            if (new ItemStack(item).getMaxStackSize() == 1) times = 1;
            // Choose a concrete item per slot, preferring what is already in the bag.
            Map<Item, Integer> have = new HashMap<>(), need = new LinkedHashMap<>();
            for (Ingredient i : r.in()) {
                Item pick = null;
                double m = 1e9;
                for (ItemStack s : i.getItems()) {
                    Item x = s.getItem();
                    int left = have.computeIfAbsent(x, y -> b.inv.count(y)) - need.getOrDefault(x, 0);
                    if (busy.contains(x) && left <= 0) continue;
                    double c = left > 0 ? 0.01 / left : b.costHere(x, 0) * (need.containsKey(x) ? 0.5 : 1);
                    if (c < m) { m = c; pick = x; }
                }
                if (pick == null) { failed.add(r); return 0; }
                need.merge(pick, 1, Integer::sum);
            }
            boolean smelt = r.kind() == Knowledge.Kind.SMELT;
            Item station = smelt ? Items.FURNACE : r.kind() == Knowledge.Kind.CRAFT3 ? Items.CRAFTING_TABLE : null;
            // The workstation comes first; making it later would use up the ingredients.
            if (station != null && !busy.contains(station) && b.inv.count(station) == 0 && Finder.nearest(level(), b.feet(), s -> s.is(((BlockItem) station).getBlock()), 16, 6, p -> true) == null) {
                sub = new Obtain(b, station, 1, busy);
                return 0;
            }
            for (var e : need.entrySet()) {
                int want = e.getValue() * times;
                if (new ItemStack(e.getKey()).getMaxStackSize() == 1) want = e.getValue();
                if (b.inv.count(e.getKey()) < want) { sub = new Obtain(b, e.getKey(), want, busy); return 0; }
            }
            if (r.kind() == Knowledge.Kind.MACHINE) {
                BlockPos m = Machines.find(b, r.type());
                if (m == null) { failed.add(r); return 0; }
                times = Math.min(times, 16);
                Map<Item, Integer> load = new LinkedHashMap<>();
                for (var e : need.entrySet()) load.put(e.getKey(), e.getValue() * times);
                sub = new Machines.Run(b, m, r, load, times);
                return 0;
            }
            sub = smelt ? new Smelt(b, r, times) : new Craft(b, r, times);
            return 0;
        }

        protected int childDone(Task c, boolean ok) {
            if (!ok && c.why.equals(OTHER_WOOD)) return wood(item) ? fail(OTHER_WOOD) : 0;
            if (!ok && c instanceof Craft && retries++ < 4) return 0;
            if (ok && current instanceof Knowledge.Rec r && r.kind() == Knowledge.Kind.MACHINE && ++rounds > 40) return fail("the machine keeps running without result");
            if (!ok) { failed.add(current); if (why.isEmpty() || current == "mine") why = c.why; if (failed.size() > 6 || lastResort()) return fail(why); }
            return 0;
        }
        private boolean lastResort() {
            Knowledge k = VincentMod.know;
            boolean recipe = k.recipes.getOrDefault(item, List.of()).stream().anyMatch(r -> !failed.contains(r) && cost(r) < 1e8);
            if (k.machines.getOrDefault(item, List.of()).stream().anyMatch(r -> !failed.contains(r) && (Powers.tailoring(r.recipe()) || Machines.find(b, r.type()) != null))) return false;
            boolean mine = !failed.contains("mine") && k.sources.getOrDefault(item, List.of()).stream().anyMatch(x -> k.usable(item, x));
            return !recipe && !mine && (failed.contains("hunt") || !k.mobs.containsKey(item));
        }
        public String describe() { return sub != null ? sub.describe() : "working out how to get " + Knowledge.name(item); }
    }

    /** Walk up to a workstation, placing one if there is none nearby; picks its own one up again afterwards. */
    static abstract class AtStation extends Task {
        private final Predicate<BlockState> type;
        private final Item item;
        protected BlockPos station;
        private boolean mine;
        AtStation(Bot b, Predicate<BlockState> type, Item item) { super(b); this.type = type; this.item = item; }
        /** True once standing at the station. */
        protected final boolean arrive() {
            if (station == null || !type.test(level().getBlockState(station))) {
                station = Finder.nearest(level(), b.feet(), type, 16, 6, p -> true);
                if (station == null) {
                    if (b.inv.count(item) == 0) { sub = new Obtain(b, item, 1); return false; }
                    for (BlockPos p : BlockPos.betweenClosed(b.feet().offset(-2, 0, -2), b.feet().offset(2, 1, 2))) {
                        if (p.equals(b.feet()) || p.equals(b.feet().above()) || !level().getBlockState(p).canBeReplaced() || !level().getFluidState(p).isEmpty()) continue;
                        if (!level().getBlockState(p.below()).isFaceSturdy(level(), p.below(), Direction.UP)) continue;
                        if (b.placeAt(p.immutable(), s -> s.is(item))) { station = p.immutable(); mine = true; break; }
                    }
                    if (station == null) sub = new Explore(b, v.getRandom().nextFloat() * 6.28f);
                    return false;
                }
            }
            if (v.getEyePosition().distanceToSqr(Vec3.atCenterOf(station)) > 16) { sub = new Go(b, Nav.reach(station), true); return false; }
            b.lookAt(Vec3.atCenterOf(station));
            return true;
        }
        /** Returns 1 when finished cleaning up. */
        protected final int pack() {
            if (!mine || station == null) return 1;
            int r = b.mine(station);
            if (r == 0) return 0;
            mine = false;
            sub = new PickUp(b, s -> s.is(item), 5);
            return 0;
        }
        protected int childDone(Task c, boolean ok) { return ok || c instanceof Explore ? 0 : fail(c.why); }
    }

    static final class Craft extends AtStation {
        private final Knowledge.Rec r;
        private int times, wait;
        Craft(Bot b, Knowledge.Rec r, int times) { super(b, s -> s.is(Blocks.CRAFTING_TABLE), Items.CRAFTING_TABLE); this.r = r; this.times = times; }
        protected int tick() {
            if (times <= 0) return pack();
            if (r.kind() == Knowledge.Kind.CRAFT3 && !arrive()) return 0;
            if (++wait < 12) return 0;
            wait = 0;
            v.swing(InteractionHand.MAIN_HAND, true);
            List<ItemStack> used = new ArrayList<>();
            for (Ingredient i : r.in()) {
                ItemStack s = b.inv.take(i, 1);
                if (s.isEmpty()) { used.forEach(b.inv::give); return times > 0 && age > 60 ? 1 : fail("I ran out of ingredients"); }
                used.add(s);
            }
            for (ItemStack s : used) if (s.hasCraftingRemainingItem()) b.inv.give(s.getCraftingRemainingItem());
            ItemStack out = r.recipe().getResultItem(level().registryAccess()).copy();
            out.onCraftedBy(level(), v, out.getCount());
            b.inv.give(out);
            times--;
            return 0;
        }
        public String describe() { return sub != null ? sub.describe() : "crafting " + Knowledge.name(r.out()); }
    }

    static final class Smelt extends AtStation {
        private final Knowledge.Rec r;
        private final int start, times;
        private boolean loaded, emptied;
        private int idle, fuelTrips;
        Smelt(Bot b, Knowledge.Rec r, int times) { super(b, s -> s.is(Blocks.FURNACE), Items.FURNACE); this.r = r; this.times = Math.min(times, 64); start = b.inv.count(r.out()); }
        protected int tick() {
            if (emptied) return pack();
            Ingredient in = r.in().get(0);
            if (!loaded && fuel() == null) {
                if (++fuelTrips > 4) return fail("I have no fuel");
                Item log = b.local(net.minecraft.tags.ItemTags.LOGS_THAT_BURN, Items.OAK_LOG);
                sub = nearCoal() ? new Obtain(b, Items.COAL, 2) : new Obtain(b, log, (in.test(new ItemStack(log)) ? times : 0) + times * 2 / 3 + 1);
                return 0;
            }
            if (!arrive()) return 0;
            if (!(level().getBlockEntity(station) instanceof AbstractFurnaceBlockEntity f)) return fail("the furnace is gone");
            if (!loaded) {
                for (int i = 0; i < 3; i++) if (!f.getItem(i).isEmpty() && (i != 1)) { if (++idle > 400) return fail("the furnace is in use"); if (i == 2) { b.inv.give(f.removeItemNoUpdate(2)); } return 0; }
                ItemStack s = b.inv.take(in, times);
                if (s.isEmpty()) return fail("I ran out of things to smelt");
                f.setItem(0, s);
                loaded = true;
                idle = 0;
            }
            if (f.getItem(1).isEmpty() && !f.getItem(0).isEmpty() && age % 10 == 0 && !lit()) {
                ItemStack fuel = fuel();
                if (fuel == null) { b.inv.give(f.removeItemNoUpdate(0)); loaded = false; return 0; }
                Item kind = fuel.getItem();
                int per = Math.max(1, ForgeHooks.getBurnTime(fuel, RecipeType.SMELTING));
                f.setItem(1, b.inv.take(x -> x.is(kind), Math.max(1, (f.getItem(0).getCount() * 200 + per - 1) / per)));
                f.setChanged();
            }
            if (!f.getItem(2).isEmpty() && (f.getItem(0).isEmpty() || f.getItem(2).getCount() >= 32)) { b.inv.give(f.removeItemNoUpdate(2)); v.swing(InteractionHand.MAIN_HAND, true); idle = 0; }
            if (f.getItem(0).isEmpty() && f.getItem(2).isEmpty()) {
                if (!f.getItem(1).isEmpty()) b.inv.give(f.removeItemNoUpdate(1));
                emptied = true;
                if (b.inv.count(r.out()) <= start) return fail("nothing came out of the furnace");
            }
            return ++idle > 20 * 60 * 11 ? fail("the furnace took too long") : 0;
        }
        private boolean lit() { BlockState s = level().getBlockState(station); return s.hasProperty(AbstractFurnaceBlock.LIT) && s.getValue(AbstractFurnaceBlock.LIT); }
        private boolean nearCoal() { return b.inv.canHarvest(Blocks.COAL_ORE.defaultBlockState()) && Finder.nearest(level(), b.feet(), s -> s.is(BlockTags.COAL_ORES), 24, 14, p -> Finder.exposed(level(), p)) != null; }
        private ItemStack fuel() {
            for (Predicate<ItemStack> p : List.<Predicate<ItemStack>>of(s -> s.is(net.minecraft.tags.ItemTags.COALS), s -> s.is(net.minecraft.tags.ItemTags.PLANKS), s -> s.is(net.minecraft.tags.ItemTags.LOGS_THAT_BURN))) {
                // The thing being smelted may double as fuel (logs to charcoal), as long as enough is left to smelt.
                int i = b.inv.slot(s -> p.test(s) && (loaded || !r.in().get(0).test(s) || b.inv.count(r.in().get(0)) > times));
                if (i >= 0) return b.inv.raw().items.get(i);
            }
            return null;
        }
        public String describe() { return sub != null ? sub.describe() : "smelting " + Knowledge.name(r.out()); }
    }

    // ------------------------------------------------------------------ chests and giving

    static final class Chest extends Task {
        private final BlockPos p;
        private final Predicate<ItemStack> want;
        private final int n;
        private final boolean take;
        private final Nav.Goal goal;
        private boolean there;
        private int wait;
        Chest(Bot b, BlockPos p, Predicate<ItemStack> want, int n, boolean take) { super(b); this.p = p; this.want = want; this.n = n; this.take = take; goal = Nav.reach(p); }
        static IItemHandler handler(ServerLevel l, BlockPos p) {
            BlockEntity e = l.getBlockEntity(p);
            if (e == null || !(e instanceof RandomizableContainerBlockEntity || BuiltInRegistries.BLOCK.getKey(e.getBlockState().getBlock()).getPath().matches(".*(chest|barrel|crate|drawer).*"))) return null;
            if (e instanceof HopperBlockEntity || e instanceof DispenserBlockEntity || e instanceof RandomizableContainerBlockEntity r && r.saveWithoutMetadata().contains("LootTable")) return null;
            return e.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
        }
        static BlockPos with(Bot b, Predicate<ItemStack> want, int r) {
            return Finder.nearest(b.v.serverLevel(), b.feet(), BlockState::hasBlockEntity, r, 8, p -> {
                IItemHandler h = handler(b.v.serverLevel(), p);
                if (h == null) return false;
                for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty() && want.test(h.getStackInSlot(i))) return true;
                return false;
            });
        }
        static BlockPos any(Bot b, int r) { return Finder.nearest(b.v.serverLevel(), b.feet(), BlockState::hasBlockEntity, r, 8, p -> handler(b.v.serverLevel(), p) != null); }
        protected int tick() {
            if (!there) {
                int r = b.nav.go(goal, false);
                if (r <= 0) return r < 0 ? fail("I can't get to the chest") : 0;
                there = true;
            }
            b.lookAt(Vec3.atCenterOf(p));
            if (++wait < 15) return 0;
            IItemHandler h = handler(level(), p);
            if (h == null) return fail("the chest is gone");
            v.swing(InteractionHand.MAIN_HAND, true);
            int left = n;
            if (take) {
                for (int i = 0; i < h.getSlots() && left > 0; i++) if (want.test(h.getStackInSlot(i))) {
                    ItemStack s = h.extractItem(i, left, false);
                    left -= s.getCount();
                    b.inv.give(s);
                }
                return left < n ? 1 : fail("the chest was empty");
            }
            boolean moved = false;
            for (int i = 0; i < b.inv.raw().items.size(); i++) {
                ItemStack s = b.inv.raw().items.get(i);
                if (s.isEmpty() || !want.test(s)) continue;
                ItemStack rest = ItemHandlerHelper.insertItemStacked(h, s.copy(), false);
                moved |= rest.getCount() < s.getCount();
                b.inv.raw().items.set(i, rest);
            }
            return moved ? 1 : fail("nothing fit in the chest");
        }
        public String describe() { return take ? "getting stuff from a chest" : "putting stuff in a chest"; }
    }

    static Task deposit(Bot b) {
        BlockPos p = Chest.any(b, 32);
        return p == null ? null : new Chest(b, p, s -> !s.isDamageableItem() && !Inv.goodFood(s) && !s.is(Items.TORCH) && !(Bot.isScaffold(s) && b.inv.count(Bot::isScaffold) <= 32), 9999, false);
    }

    static final class Give extends Task {
        private final Item item;
        private final int n;
        private Nav.Goal g;
        private BlockPos at;
        private boolean got;
        Give(Bot b, Item item, int n) { super(b); this.item = item; this.n = n; }
        protected int tick() {
            if (!got) { got = true; if (b.inv.count(item) < n) { sub = new Obtain(b, item, n); return 0; } }
            ServerPlayer o = b.owner();
            if (o == null || o.level() != v.level()) return fail("I don't know where you are");
            if (o.distanceTo(v) > 3.5 || !v.hasLineOfSight(o)) {
                if (at == null || !at.closerThan(o.blockPosition(), 2)) { at = o.blockPosition(); g = Nav.near(at, 2.5); }
                int r = b.nav.go(g, true);
                if (r < 0) { if (VincentMod.TELEPORT.get()) v.warpTo(o); else return fail("I can't reach you"); }
                if (r > 0) at = null;
                return 0;
            }
            b.lookAt(o.getEyePosition());
            if (age % 10 != 0) return 0;
            ItemStack s = b.inv.take(x -> x.is(item), n);
            if (s.isEmpty()) return fail("I don't have it anymore");
            ItemEntity e = v.drop(s, false, true);
            if (e != null) { e.setTarget(o.getUUID()); e.setPickUpDelay(10); }
            return 1;
        }
        public String describe() { return sub != null ? sub.describe() : "bringing you " + Knowledge.name(item); }
    }

    static final class Recover extends Task {
        private final BlockPos p;
        Recover(Bot b, BlockPos p) { super(b); this.p = p; sub = new Go(b, Nav.near(p, 3), true); }
        protected int tick() { return 1; }
        protected int childDone(Task c, boolean ok) {
            if (c instanceof Go && ok) { sub = new PickUp(b, s -> true, 10); return 0; }
            return ok ? PickUp.find(b, s -> true, 10) != null && age < 1200 ? again() : 1 : fail(c.why);
        }
        private int again() { sub = new PickUp(b, s -> true, 10); return 0; }
        public String describe() { return "getting my stuff back"; }
    }

    /** Dig in and wait for morning. */
    static final class Shelter extends Task {
        private Nav.Goal g;
        private BlockPos roof;
        private int tries;
        private boolean mined;
        Shelter(Bot b) { super(b); }
        protected int tick() {
            if (level().isDay()) return 1;
            // Chased out by something: dig a new hole.
            if (roof != null && !b.feet().closerThan(roof.below(2), 3) && level().canSeeSky(b.feet().above())) { roof = null; g = null; tries = 0; }
            if (g == null) g = Nav.exact(b.feet().below(3));
            if (roof == null) {
                int r = b.nav.go(g, true);
                if (r < 0) return fail("I couldn't dig a shelter");
                if (r > 0) roof = b.feet().above(2);
                return 0;
            }
            if (level().getBlockState(roof).canBeReplaced() && age % 10 == 0 && tries++ < 20) { b.placeAt(roof, s -> Bot.isScaffold(s) || s.is(net.minecraft.tags.ItemTags.PLANKS)); return 0; }
            // Nights are for mining.
            if (!mined && b.inv.canHarvest(Blocks.IRON_ORE.defaultBlockState())) { mined = true; sub = new Obtain(b, Items.RAW_IRON, b.inv.count(Items.RAW_IRON) + 12); }
            return 0;
        }
        protected int childDone(Task c, boolean ok) { return 0; }
        public String describe() { return sub != null ? sub.describe() : "waiting for morning"; }
    }

    /** Fly with a power or suit: to a spot, or after the player when the target is null. */
    static final class Fly extends Task {
        private final Vec3 target;
        private int tries, near;
        private boolean landing;
        Fly(Bot b, Vec3 target) { super(b); this.target = target; }
        protected int tick() {
            ServerPlayer o = b.owner();
            if (target == null && (o == null || o.level() != v.level())) return end(-1, "I lost you");
            Vec3 to = target != null ? target : o.position();
            boolean leaderFlies = target == null && (Powers.flying(o) || o.getAbilities().flying || !o.onGround());
            if (!Powers.canFly(v)) {
                // Flight may be a switch that is still off.
                Powers.Power p = Powers.usable(v).stream().filter(x -> x.flight() && !x.on()).findFirst().orElse(null);
                if (p == null || ++tries > 60) return end(-1, "I can't fly right now");
                if (tries % 20 == 1) Powers.press(v, p, true);
                return 0;
            }
            if (!Powers.flying(v)) {
                if (landing && v.onGround()) return end(1, "");
                if (++tries > 200) return end(-1, "I can't get off the ground here");
                if (v.onGround()) b.jump(); else if (v.getDeltaMovement().y < 0.15) Powers.fly(v, true);
                return 0;
            }
            Vec3 at = v.position();
            double dx = to.x - at.x, dz = to.z - at.z, flat = Math.sqrt(dx * dx + dz * dz);
            int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
            if (flat < 5 && !leaderFlies) landing = true;
            if (flat > 10) landing = false;
            if (landing) {
                Powers.steer(v, false, false);
                v.setShiftKeyDown(at.y - ground > 1.2);
                if (at.y - ground <= 1.6 || at.y <= to.y + 1.2 && flat < 6) { Powers.fly(v, false); v.fallDistance = 0; }
                return age > 2400 ? end(-1, "I can't land here") : 0;
            }
            // Look ahead for terrain and climb over it.
            Vec3 dir = flat < 0.1 ? Vec3.ZERO : new Vec3(dx / flat, 0, dz / flat);
            double high = ground;
            for (int i = 4; i <= 16; i += 4) high = Math.max(high, level().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x + dir.x * i), (int) Math.floor(at.z + dir.z * i)));
            double height = flat > 12 ? Math.max(high + 4, to.y + 2) : to.y + (leaderFlies ? 0.5 : 2);
            boolean close = flat < 4 && Math.abs(to.y - at.y) < 3;
            if (close) { Powers.steer(v, false, false); b.lookAt(target == null ? o.getEyePosition() : to); if (target != null || ++near > 200) landing = !leaderFlies; return 0; }
            near = 0;
            double climb = height - at.y;
            b.lookAt(v.getEyePosition().add(dir.x * 10, Math.max(-8, Math.min(8, climb)), dir.z * 10));
            boolean blocked = v.horizontalCollision;
            Powers.steer(v, !blocked && flat > 2, blocked || climb > 6);
            return age > 20 * 60 * 5 && target != null ? end(-1, "it's too far") : 0;
        }
        private int end(int r, String reason) { Powers.steer(v, false, false); if (Powers.flying(v)) Powers.fly(v, false); why = reason; return r; }
        public String describe() { return "flying"; }
    }

    /** Tells the player why something can't be done. */
    static final class Cannot extends Task {
        private final String reason;
        Cannot(Bot b, String reason) { super(b); this.reason = reason; }
        protected int tick() { return age < 10 ? 0 : fail(reason); }
    }

    /** Use one power: offensive ones are aimed at a monster or at what the player looks at. */
    static final class UsePower extends Task {
        private final Powers.Power p;
        private final BlockPos aim;
        private final Set<String> before = new HashSet<>();
        private boolean fired;
        private int wait;
        UsePower(Bot b, Powers.Power p, BlockPos aim) { super(b); this.p = p; this.aim = aim; }
        protected int tick() {
            if (fired) {
                if (b.usingPower()) return 0;
                // Did this only select the attack? Then the real one has just appeared.
                if (p.offensive() || p.press() == Powers.Press.HOLD) return 1;
                Powers.Power real = Powers.usable(v).stream().filter(x -> !before.contains(x.key()) && x.offensive() && !x.cooling()).findFirst().orElse(null);
                if (real != null) { sub = new UsePower(b, real, aim); before.add(real.key()); return 0; }
                return ++wait > 12 ? 1 : 0;
            }
            if (p.cooling()) return fail(p.name() + " is still recharging");
            if (p.offensive()) {
                LivingEntity e = v.level().getEntitiesOfClass(Mob.class, v.getBoundingBox().inflate(p.range()), x -> x instanceof net.minecraft.world.entity.monster.Enemy && x.isAlive() && v.hasLineOfSight(x)).stream().min(Comparator.comparingDouble(x -> x.distanceToSqr(v))).orElse(null);
                Vec3 at = e != null ? e.getBoundingBox().getCenter() : aim != null ? Vec3.atCenterOf(aim) : null;
                if (at != null) b.lookAt(at);
                if (age < 10) return 0;
            }
            Powers.usable(v).forEach(x -> before.add(x.key()));
            b.use(p, p.name().toLowerCase(Locale.ROOT).contains("charge") ? 80 : 40);
            fired = true;
            return 0;
        }
        public String describe() { return "using " + p.name(); }
    }

    /** Use an item on himself: drink, inject, throw, read. */
    static final class UseItem extends Task {
        private final Item i;
        private boolean started;
        UseItem(Bot b, Item i) { super(b); this.i = i; }
        protected int tick() {
            if (started) return v.isUsingItem() && age < 200 ? 0 : 1;
            if (!b.inv.hold(s -> s.is(i))) return fail("I don't have " + Knowledge.name(i));
            if (age < 8) return 0;
            var r = v.gameMode.useItem(v, level(), v.getMainHandItem(), InteractionHand.MAIN_HAND);
            v.swing(InteractionHand.MAIN_HAND, true);
            started = true;
            if (v.containerMenu != v.inventoryMenu) v.closeContainer();
            return r.consumesAction() ? 0 : fail("nothing happened");
        }
        public String describe() { return "using " + Knowledge.name(i); }
    }

    /** Get every piece of a suit and put it on. */
    static final class Wear extends Task {
        private final List<Item> pieces;
        private int at;
        Wear(Bot b, List<Item> pieces) { super(b); this.pieces = pieces; }
        protected int tick() {
            while (at < pieces.size()) {
                Item i = pieces.get(at);
                boolean on = false;
                for (ItemStack s : v.getArmorSlots()) on |= s.is(i);
                on |= Curio.wears(v, s -> s.is(i));
                if (on) { at++; continue; }
                if (b.inv.count(i) == 0) { sub = new Obtain(b, i, 1); return 0; }
                b.inv.wear(i);
                at++;
            }
            return 1;
        }
        public String describe() { return sub != null ? sub.describe() : "suiting up"; }
    }

    static final class Kill extends Task {
        private final LivingEntity e;
        Kill(Bot b, LivingEntity e) { super(b); this.e = e; }
        protected int tick() { return b.attack(e) ? 1 : age > 1200 ? fail("it got away") : 0; }
        public String describe() { return "fighting " + e.getName().getString(); }
    }

    /** Stock up on meat and cook it. */
    static final class Food extends Task {
        private final boolean share;
        private boolean cooked;
        Food(Bot b) { this(b, false); }
        Food(Bot b, boolean share) { super(b); this.share = share; }
        protected int tick() {
            List<EntityType<?>> prey = List.of(EntityType.COW, EntityType.PIG, EntityType.SHEEP, EntityType.CHICKEN, EntityType.RABBIT, EntityType.MOOSHROOM);
            Predicate<ItemStack> meat = s -> s.is(Items.BEEF) || s.is(Items.PORKCHOP) || s.is(Items.MUTTON) || s.is(Items.CHICKEN) || s.is(Items.RABBIT);
            if (age <= 1 && b.inv.count(meat) < 8) { sub = new Hunt(b, prey, meat, 8); return 0; }
            if (cooked) return finish();
            for (var e : Map.of(Items.BEEF, Items.COOKED_BEEF, Items.PORKCHOP, Items.COOKED_PORKCHOP, Items.MUTTON, Items.COOKED_MUTTON, Items.CHICKEN, Items.COOKED_CHICKEN, Items.RABBIT, Items.COOKED_RABBIT).entrySet()) {
                int n = b.inv.count(e.getKey());
                if (n > 0) { sub = new Obtain(b, e.getValue(), b.inv.count(e.getValue()) + n); return 0; }
            }
            cooked = true;
            return finish();
        }
        private int finish() {
            int s = b.inv.bestFood(false);
            if (s < 0) return fail("I found nothing to eat");
            if (!share || given) return 1;
            given = true;
            Item f = b.inv.raw().items.get(s).getItem();
            sub = new Give(b, f, Math.min(4, b.inv.count(f)));
            return 0;
        }
        private boolean given;
        protected int childDone(Task c, boolean ok) { if (!ok) cooked = c instanceof Obtain; return 0; }
        public String describe() { return sub != null ? sub.describe() : "getting food"; }
    }

    // ------------------------------------------------------------------ building

    static final class Build extends Task {
        private record Cell(BlockPos p, char kind) {}
        private final String what;
        private final List<Cell> cells = new ArrayList<>();
        private final Set<Cell> skipped = new HashSet<>();
        private Item wall, door;
        private int at, wait, need;
        private Nav.Goal g;
        private boolean stocked, noDoor;
        Build(Bot b, String what) { super(b); this.what = what; }

        /** Finds flat ground close by and lays out the plan there. */
        private boolean plan() {
            int r = what.contains("tower") ? 2 : what.contains("big") ? 4 : 3, h = what.contains("tower") ? 8 : 3;
            BlockPos f = b.feet(), site = null;
            int low = Integer.MAX_VALUE;
            for (int dx = -16; dx <= 16; dx += 2) for (int dz = -16; dz <= 16; dz += 2) {
                int x = f.getX() + dx, z = f.getZ() + dz, min = 999, max = -999;
                boolean bad = Math.abs(dx) <= r && Math.abs(dz) <= r && b.owner() != null;
                for (int i = -r - 1; i <= r + 1 && !bad; i++) for (int j = -r - 1; j <= r + 1 && !bad; j++) {
                    int y = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + i, z + j);
                    min = Math.min(min, y);
                    max = Math.max(max, y);
                    BlockState g = level().getBlockState(new BlockPos(x + i, y - 1, z + j));
                    if (!Bot.natural(g) || !g.getFluidState().isEmpty()) bad = true;
                }
                int score = (max - min) * 40 + Math.abs(dx) + Math.abs(dz) + Math.abs(min - f.getY()) * 5;
                if (!bad && max - min <= 2 && score < low) { low = score; site = new BlockPos(x, max, z); }
            }
            if (site == null) return false;
            for (int y = 0; y < h; y++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
                boolean edge = Math.abs(i) == r || Math.abs(j) == r;
                BlockPos p = site.offset(i, y, j);
                if (!edge) { cells.add(new Cell(p, ' ')); continue; }
                if (i == 0 && j == r && y < 2) { cells.add(new Cell(p, 'D')); continue; }
                boolean window = y % 3 == 1 && (i == 0 || j == 0) && h == 3;
                cells.add(new Cell(p, window ? 'G' : 'W'));
            }
            // Foundation under the walls, then the shell from the bottom up, then the roof from the edge inwards.
            List<Cell> base = new ArrayList<>();
            for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) for (int y = -2; y < 0; y++)
                if (level().getBlockState(site.offset(i, y, j)).canBeReplaced()) base.add(new Cell(site.offset(i, y, j), 'W'));
            cells.addAll(0, base);
            for (int ring = r; ring >= 0; ring--) for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++)
                if (Math.max(Math.abs(i), Math.abs(j)) == ring) cells.add(new Cell(site.offset(i, h, j), 'W'));
            cells.add(new Cell(site.offset(r - 1, 0, -r + 1), 'T'));
            cells.add(new Cell(site.offset(-r + 1, 0, -r + 1), 'T'));
            cells.sort(Comparator.comparingInt(c -> c.kind == 'D' ? 2 : c.kind == 'T' ? 1 : 0));
            for (Cell c : cells) if (c.kind == 'W' || c.kind == 'G') need++;
            return true;
        }

        protected int tick() {
            if (cells.isEmpty() && !plan()) return fail("I can't find a flat spot around here");
            if (!stocked) {
                // Use whatever full block is already around in quantity, otherwise planks.
                if (!noDoor && b.inv.count(s -> s.is(net.minecraft.tags.ItemTags.WOODEN_DOORS)) == 0) { door = BuiltInRegistries.ITEM.get(new net.minecraft.resources.ResourceLocation(BuiltInRegistries.ITEM.getKey(b.local(net.minecraft.tags.ItemTags.PLANKS, Items.OAK_PLANKS)).toString().replace("_planks", "_door")));
                    if (door == Items.AIR) door = Items.OAK_DOOR;
                    sub = new Obtain(b, door, 1);
                    return 0;
                }
                for (ItemStack s : b.inv.all())
                    if (wall == null && !s.isEmpty() && (s.is(net.minecraft.tags.ItemTags.PLANKS) || s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.STONE_BRICKS)) && b.inv.count(s.getItem()) >= need + 4) wall = s.getItem();
                if (wall == null) { sub = new Obtain(b, what.contains("stone") || what.contains("cobble") || what.contains("tower") ? Items.COBBLESTONE : b.local(net.minecraft.tags.ItemTags.PLANKS, Items.OAK_PLANKS), need + 4); return 0; }
                stocked = true;
            }
            while (at < cells.size() && done(cells.get(at))) { at++; g = null; wait = 0; }
            if (at >= cells.size()) return 1;
            Cell c = cells.get(at);
            BlockState s = level().getBlockState(c.p);
            if (g == null) g = Nav.reach(c.p);
            int r = b.nav.go(g, wait > 0);
            if (r < 0) { if (++wait > 3) { skipped.add(c); at++; wait = 0; } g = null; return 0; }
            if (r == 0) return 0;
            if (!s.canBeReplaced()) {
                int m = b.mine(c.p);
                if (m < 0) { skipped.add(c); at++; g = null; }
                return 0;
            }
            if (c.kind == ' ') return 0;
            if (age % 4 != 0) return 0;
            Predicate<ItemStack> item = c.kind == 'D' ? x -> x.is(net.minecraft.tags.ItemTags.WOODEN_DOORS) : c.kind == 'T' ? x -> x.is(Items.TORCH)
                : c.kind == 'G' && b.inv.count(GLASS) > 0 ? GLASS : x -> x.is(wall);
            if (b.inv.count(item) == 0) {
                if (c.kind != 'W' && c.kind != 'G') { skipped.add(c); at++; g = null; return 0; }
                sub = new Obtain(b, wall, 16);
                return 0;
            }
            if (!b.placeAt(c.p, item) && ++wait > 10) { skipped.add(c); at++; wait = 0; g = null; }
            return 0;
        }
        private static final Predicate<ItemStack> GLASS = s -> s.is(Tags.Items.GLASS);
        private boolean done(Cell c) {
            if (skipped.contains(c)) return true;
            BlockState s = level().getBlockState(c.p);
            return switch (c.kind) {
                case ' ' -> s.canBeReplaced() || !Bot.natural(s);
                case 'D' -> s.getBlock() instanceof DoorBlock;
                case 'T' -> !s.isAir();
                default -> !s.canBeReplaced() && !Bot.natural(s);
            };
        }
        protected int childDone(Task c, boolean ok) {
            if (ok) return 0;
            if (stocked || !(c instanceof Obtain o) || o.item != door || noDoor) return fail(c.why);
            noDoor = true;
            return 0;
        }
        public String describe() { return sub != null ? "gathering materials, " + sub.describe() : "building, " + (cells.isEmpty() ? 0 : at * 100 / cells.size()) + "%"; }
    }
}
