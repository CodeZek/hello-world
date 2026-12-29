package vincent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;

import java.util.*;
import java.util.function.Predicate;

/** Working with blocks from other mods: through their item slots like a hopper would, or by clicking them like a player. */
final class Machines {
    static volatile Map<String, Set<Block>> fromJei = Map.of();

    static String id(Block b) { return BuiltInRegistries.BLOCK.getKey(b).toString(); }
    static String name(Block b) { return BuiltInRegistries.BLOCK.getKey(b).getPath().replace('_', ' '); }

    /** Whether this block carries out recipes of the given type: known from JEI, taught by the player, or guessed from the names. */
    static boolean runs(Block b, String type) {
        return known.computeIfAbsent(type, x -> new IdentityHashMap<>()).computeIfAbsent(b, x -> works(x, type));
    }

    private static final Map<String, Map<Block, Boolean>> known = new HashMap<>();
    private static final Map<String, String> wanted = new HashMap<>();
    static void forget() { known.clear(); wanted.clear(); }

    private static boolean works(Block b, String type) {
        if (fromJei.getOrDefault(type, Set.of()).contains(b)) return true;
        if (id(b).equals(VincentMod.brain.library.machines().get(type))) return true;
        ResourceLocation k = BuiltInRegistries.BLOCK.getKey(b), t = ResourceLocation.tryParse(type);
        if (t == null || !k.getNamespace().equals(t.getNamespace()) || k.getNamespace().equals("minecraft")) return false;
        if (type.equals("botania:mana_infusion")) return k.getPath().endsWith("pool");
        for (String w : t.getPath().split("[_/]")) {
            String stem = w.replaceFirst("(ing|er|or|ion|s)$", "");
            if (stem.length() >= 3) for (String p : k.getPath().split("_")) if (p.startsWith(stem.substring(0, Math.min(4, stem.length())))) return true;
        }
        return false;
    }

    static BlockPos find(Bot b, String type) {
        if (b.v.tickCount - foundAt > 20 || b.v.tickCount < foundAt) { found.clear(); foundAt = b.v.tickCount; }
        if (found.containsKey(type)) return found.get(type);
        BlockPos p = search(b, type);
        found.put(type, p);
        return p;
    }

    private static final Map<String, BlockPos> found = new HashMap<>();
    private static int foundAt;

    private static BlockPos search(Bot b, String type) {
        return Finder.nearest(b.v.serverLevel(), b.feet(), s -> !s.isAir() && !BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("minecraft") && runs(s.getBlock(), type), 32, 10, p -> true);
    }

    /** What would be needed, for telling the player. */
    static String wanted(String type) { return wanted.computeIfAbsent(type, Machines::whichOne); }

    private static String whichOne(String type) {
        Set<Block> s = fromJei.getOrDefault(type, Set.of());
        if (!s.isEmpty()) return name(s.iterator().next());
        for (Block b : BuiltInRegistries.BLOCK) if (runs(b, type)) return name(b);
        return "machine for " + type.substring(type.indexOf(':') + 1).replace('_', ' ');
    }

    /** The spot where the items go: Create's press and mixer work on what lies two blocks below them. */
    static BlockPos work(ServerLevel l, BlockPos p) {
        String s = id(l.getBlockState(p).getBlock());
        return s.equals("create:mechanical_press") || s.equals("create:mechanical_mixer") || s.equals("create:deployer") ? p.below(2) : p;
    }

    // ---- item slots ----

    private static List<IItemHandler> sides(ServerLevel l, BlockPos p) {
        BlockEntity e = l.getBlockEntity(p);
        List<IItemHandler> out = new ArrayList<>();
        if (e == null) return out;
        for (Direction d : new Direction[]{Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN, null})
            e.getCapability(ForgeCapabilities.ITEM_HANDLER, d).ifPresent(h -> { if (!out.contains(h)) out.add(h); });
        return out;
    }

    static boolean hasSlots(ServerLevel l, BlockPos p) { return !sides(l, p).isEmpty(); }

    /** Insert as much as fits; returns what is left over. */
    static ItemStack insert(ServerLevel l, BlockPos p, ItemStack s) {
        for (IItemHandler h : sides(l, p)) for (int i = 0; i < h.getSlots() && !s.isEmpty(); i++) if (h.isItemValid(i, s)) s = h.insertItem(i, s, false);
        return s;
    }

    /** Bowls and the like go in from the side; from the top they would count as an ingredient. */
    private static ItemStack serve(ServerLevel l, BlockPos p, ItemStack s) {
        BlockEntity e = l.getBlockEntity(p);
        if (e != null) for (Direction d : Direction.Plane.HORIZONTAL) {
            IItemHandler h = e.getCapability(ForgeCapabilities.ITEM_HANDLER, d).orElse(null);
            if (h != null) for (int i = 0; i < h.getSlots() && !s.isEmpty(); i++) s = h.insertItem(i, s, false);
        }
        return s;
    }

    static ItemStack extract(ServerLevel l, BlockPos p, Predicate<ItemStack> want, int max) {
        for (IItemHandler h : sides(l, p)) for (int i = 0; i < h.getSlots(); i++) {
            if (h.getStackInSlot(i).isEmpty() || !want.test(h.getStackInSlot(i))) continue;
            ItemStack s = h.extractItem(i, max, false);
            if (!s.isEmpty()) return s;
        }
        return ItemStack.EMPTY;
    }

    static String contents(ServerLevel l, BlockPos p) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (IItemHandler h : sides(l, p)) { for (int i = 0; i < h.getSlots(); i++) { ItemStack s = h.getStackInSlot(i); if (!s.isEmpty()) m.merge(Knowledge.name(s.getItem()), s.getCount(), Math::max); } }
        return m.isEmpty() ? "" : m.toString().replaceAll("[{}]", "").replace("=", " x");
    }

    /** Why a machine might be standing still, or null if nothing looks wrong. */
    static String problem(ServerLevel l, BlockPos p) {
        BlockEntity e = l.getBlockEntity(p);
        if (e == null) return null;
        for (Direction d : new Direction[]{null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            var c = e.getCapability(ForgeCapabilities.ENERGY, d).resolve();
            if (c.isPresent() && c.get().getMaxEnergyStored() > 0) return c.get().getEnergyStored() <= 0 ? "it has no power" : null;
        }
        if (id(e.getBlockState().getBlock()).startsWith("create")) try {
            if (e.getClass().getMethod("getSpeed").invoke(e) instanceof Float f && f == 0) return "it isn't turning, it needs rotation";
        } catch (ReflectiveOperationException ignored) {}
        return null;
    }

    // ---- clicking ----

    /** Right click a block with whatever is held, as a player would. */
    static boolean click(Bot b, BlockPos p, boolean sneak) {
        Vincent v = b.v;
        Vec3 eye = v.getEyePosition(), c = Vec3.atCenterOf(p);
        var shape = v.level().getBlockState(p).getShape(v.level(), p);
        if (!shape.isEmpty()) c = shape.bounds().getCenter().add(p.getX(), p.getY(), p.getZ());
        BlockHitResult hit = shape.isEmpty() ? null : shape.clip(eye, c.add(c.subtract(eye).scale(0.3)), p);
        if (hit == null) hit = new BlockHitResult(c, Direction.getNearest(eye.x - c.x, eye.y - c.y, eye.z - c.z), p, false);
        v.setShiftKeyDown(sneak);
        var r = v.gameMode.useItemOn(v, v.level(), v.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        if (!r.consumesAction() && !v.getMainHandItem().isEmpty()) r = v.gameMode.useItem(v, v.level(), v.getMainHandItem(), InteractionHand.MAIN_HAND);
        v.setShiftKeyDown(false);
        v.swing(InteractionHand.MAIN_HAND, true);
        if (v.containerMenu != v.inventoryMenu) v.closeContainer();
        return r.consumesAction();
    }

    // ---- tasks ----

    static abstract class AtBlock extends Task {
        protected final BlockPos p;
        private final Nav.Goal g;
        private boolean there;
        AtBlock(Bot b, BlockPos p) { super(b); this.p = p; g = Nav.reach(p); }
        /** 1 when standing in reach. */
        protected final int approach() {
            if (there && v.getEyePosition().distanceToSqr(Vec3.atCenterOf(p)) < 30) { b.lookAt(Vec3.atCenterOf(p)); return 1; }
            int r = b.nav.go(g, false);
            there = r > 0;
            return r < 0 ? fail("I can't reach it") : 0;
        }
    }

    /** Click a block, optionally with a certain item in hand. */
    static final class Use extends AtBlock {
        private final Item with;
        private int wait;
        Use(Bot b, BlockPos p, Item with) { super(b, p); this.with = with; }
        protected int tick() {
            if (with != null && b.inv.count(with) == 0) { if (age > 12000) return fail("I don't have " + Knowledge.name(with)); sub = new Obtain(b, with, 1); return 0; }
            int r = approach();
            if (r <= 0) return r;
            if (++wait < 12) return 0;
            if (with != null) b.inv.hold(s -> s.is(with)); else b.emptyHand();
            return click(b, p, false) ? 1 : fail("nothing happens when I click it");
        }
        public String describe() { return sub != null ? sub.describe() : "using the " + name(level().getBlockState(p).getBlock()); }
    }

    static final class Put extends AtBlock {
        private final Item item;
        private final int n;
        private int wait;
        Put(Bot b, BlockPos p, Item item, int n) { super(b, p); this.item = item; this.n = n; }
        protected int tick() {
            if (wait == 0 && b.inv.count(item) < n) { if (age > 24000) return fail("I couldn't get enough " + Knowledge.name(item)); sub = new Obtain(b, item, n); return 0; }
            int r = approach();
            if (r <= 0) return r;
            if (++wait < 12) return 0;
            BlockPos w = work(level(), p);
            if (!hasSlots(level(), w)) { b.inv.hold(s -> s.is(item)); return click(b, p, false) ? 1 : fail("it doesn't take items"); }
            ItemStack s = b.inv.take(x -> x.is(item), n);
            int had = s.getCount();
            ItemStack left = insert(level(), w, s);
            v.swing(InteractionHand.MAIN_HAND, true);
            b.inv.give(left);
            return left.getCount() < had ? 1 : fail("the " + name(level().getBlockState(p).getBlock()) + " doesn't accept " + Knowledge.name(item));
        }
        public String describe() { return sub != null ? sub.describe() : "filling the " + name(level().getBlockState(p).getBlock()); }
    }

    static final class TakeOut extends AtBlock {
        private final Predicate<ItemStack> want;
        private int wait, got;
        TakeOut(Bot b, BlockPos p, Predicate<ItemStack> want) { super(b, p); this.want = want; }
        protected int tick() {
            int r = approach();
            if (r <= 0) return r;
            if (++wait < 12) return 0;
            ItemStack s = b.inv.freeSlots() == 0 ? ItemStack.EMPTY : extract(level(), work(level(), p), want, 64);
            if (s.isEmpty()) {
                if (got > 0) return 1;
                String in = contents(level(), work(level(), p)), wrong = problem(level(), p);
                return fail(in.isEmpty() ? "it's empty" : "nothing is finished, it still holds " + in + (wrong == null ? "" : " and " + wrong));
            }
            got += s.getCount();
            b.inv.give(s);
            return 0;
        }
        public String describe() { return "emptying the " + name(level().getBlockState(p).getBlock()); }
    }

    /** Run a recipe through a machine: load, start if needed, wait, unload. */
    static final class Run extends AtBlock {
        private final Knowledge.Rec r;
        private final int times, before;
        private final Map<Item, Integer> need;
        private boolean loaded;
        private int wait, idle, last;
        Run(Bot b, BlockPos p, Knowledge.Rec r, Map<Item, Integer> need, int times) {
            super(b, p);
            this.r = r;
            this.times = times;
            this.need = need;
            before = b.inv.count(r.out());
        }
        protected int tick() {
            int a = approach();
            if (a <= 0) return a;
            BlockPos w = work(level(), p);
            String block = name(level().getBlockState(p).getBlock());
            if (!loaded) {
                if (++wait < 12) return 0;
                if (r.type().equals("botania:mana_infusion")) return pool(w);
                if (!w.equals(p) && !hasSlots(level(), w)) return fail("there's nothing under the " + block + " to put the items on");
                if (!hasSlots(level(), w)) return fail("I don't know how to put things in the " + block);
                // One round at a time, so mixed recipes don't clog the slots.
                for (var e : need.entrySet()) {
                    ItemStack s = b.inv.take(x -> x.is(e.getKey()), e.getValue());
                    int had = s.getCount();
                    ItemStack left = insert(level(), w, s);
                    b.inv.give(left);
                    if (left.getCount() == had) { empty(w); return fail("the " + block + " doesn't accept " + Knowledge.name(e.getKey())); }
                }
                // Meals that are served in something need that something as well.
                ItemStack out = new ItemStack(r.out());
                if (r.type().endsWith(":cooking") && out.hasCraftingRemainingItem()) {
                    Item bowl = out.getCraftingRemainingItem().getItem();
                    if (!need.containsKey(bowl)) {
                        if (b.inv.count(bowl) < times) { empty(w); if (age > 6000) return fail("I need a " + Knowledge.name(bowl)); sub = new Task.Obtain(b, bowl, times); wait = 0; return 0; }
                        b.inv.give(serve(level(), w, b.inv.take(x -> x.is(bowl), times)));
                    }
                }
                v.swing(InteractionHand.MAIN_HAND, true);
                loaded = true;
            }
            if (age % 10 == 0) {
                ItemStack s = extract(level(), w, x -> x.is(r.out()), 64);
                if (!s.isEmpty()) { b.inv.give(s); idle = 0; v.swing(InteractionHand.MAIN_HAND, true); }
                if (Task.PickUp.find(b, x -> x.is(r.out()), 4) != null) { sub = new Task.PickUp(b, x -> x.is(r.out()), 4); return 0; }
            }
            int got = b.inv.count(r.out()) - before;
            if (got >= times * r.count()) return 1;
            if (got != last) { last = got; idle = 0; }
            idle++;
            // Things that need a hand: a knife on the cutting board, a turn of the crank.
            if (idle % 20 == 5 && id(level().getBlockState(p).getBlock()).equals("farmersdelight:cutting_board")) {
                if (b.inv.hold(x -> BuiltInRegistries.ITEM.getKey(x.getItem()).getPath().contains("knife")) || b.inv.hold(x -> x.getItem() instanceof AxeItem)) click(b, p, false);
                else { empty(w); return fail("I need a knife for the cutting board"); }
            }
            if (idle % 8 == 0) {
                BlockPos crank = Finder.nearest(level(), p, s -> id(s.getBlock()).equals("create:hand_crank"), 4, 3, x -> v.getEyePosition().distanceToSqr(Vec3.atCenterOf(x)) < 25);
                if (crank != null) { b.emptyHand(); click(b, crank, false); }
            }
            String wrong = idle > 100 ? problem(level(), p) : null;
            if (wrong != null || idle > 1200) {
                empty(w);
                return got > 0 ? 1 : fail("the " + block + " doesn't do anything" + (wrong == null ? "" : ": " + wrong));
            }
            return 0;
        }
        /** Botania: throw the item in the pool and fish out the result. */
        private int pool(BlockPos w) {
            for (var e : need.entrySet()) {
                ItemStack s = b.inv.take(x -> x.is(e.getKey()), 1);
                if (s.isEmpty()) return fail("I ran out of ingredients");
                var drop = new net.minecraft.world.entity.item.ItemEntity(level(), w.getX() + .5, w.getY() + 1, w.getZ() + .5, s);
                drop.setDeltaMovement(Vec3.ZERO);
                drop.setPickUpDelay(20);
                level().addFreshEntity(drop);
            }
            if (b.inv.count(r.out()) - before >= times * r.count()) return 1;
            loaded = need.keySet().stream().allMatch(i -> b.inv.count(i) == 0);
            wait = 0;
            return 0;
        }
        private void empty(BlockPos w) { for (int i = 0; i < 16; i++) { ItemStack s = extract(level(), w, x -> need.containsKey(x.getItem()) || x.is(r.out()), 64); if (s.isEmpty()) return; b.inv.give(s); } }
        protected int childDone(Task c, boolean ok) { return 0; }
        public String describe() { return sub != null ? sub.describe() : "running the " + name(level().getBlockState(p).getBlock()); }
    }

    // ---- which block does the player mean ----

    /** The block someone looks at. */
    static BlockPos looked(net.minecraft.world.entity.player.Player o) {
        HitResult h = o.pick(24, 1, false);
        return h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : null;
    }

    static BlockPos resolve(Bot b, String text, BlockPos looked) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("\\b(the|a|an|de|het|een|block|blok|machine|over there|here)\\b", " ").trim();
        if (t.isEmpty() || t.matches("(this|that|it|this one|that one|dit|dat|deze|die|hem)")) return looked;
        Set<String> q = new HashSet<>(Guides.words(t));
        if (q.isEmpty()) return looked;
        if (looked != null && new HashSet<>(Guides.words(name(b.v.level().getBlockState(looked).getBlock()))).containsAll(q)) return looked;
        return Finder.nearest(b.v.serverLevel(), b.feet(), s -> !s.isAir() && !Bot.natural(s) && new HashSet<>(Guides.words(name(s.getBlock()))).containsAll(q), 24, 8, p -> true);
    }
}
