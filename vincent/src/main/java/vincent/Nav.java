package vincent;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.Tags;

import java.util.*;

/** Path finding (walk, jump, drop, swim, climb, dig, bridge, pillar) and following the result by player input. */
public final class Nav {
    public interface Goal {
        boolean at(BlockPos p);
        double h(BlockPos p);
    }

    /** Stand within r blocks of t. */
    public static Goal near(BlockPos t, double r) {
        return new Goal() {
            public boolean at(BlockPos p) { return p.distSqr(t) <= r * r; }
            public double h(BlockPos p) { return Math.max(0, dist(p, t) - r); }
        };
    }

    public static Goal exact(BlockPos t) { return near(t, 0.1); }

    /** Stand somewhere from which block t can be reached, but not in the way of it. */
    public static Goal reach(BlockPos t) {
        return new Goal() {
            public boolean at(BlockPos p) {
                if (p.equals(t) || p.above().equals(t)) return false;
                double dx = p.getX() - t.getX(), dy = p.getY() + 1.1 - t.getY(), dz = p.getZ() - t.getZ();
                return dx * dx + dy * dy + dz * dz <= 3.6 * 3.6;
            }
            public double h(BlockPos p) { return Math.max(0, dist(p, t) - 3); }
        };
    }

    static double dist(BlockPos a, BlockPos b) {
        double dx = Math.abs(a.getX() - b.getX()), dz = Math.abs(a.getZ() - b.getZ()), dy = Math.abs(a.getY() - b.getY());
        return Math.max(dx, dz) + 0.41 * Math.min(dx, dz) + dy * 1.2;
    }

    private enum Kind { WALK, DIAGONAL, UP, DOWN, BRIDGE, PILLAR, DIG, SWIM, CLIMB }

    private static final class Node {
        final BlockPos p;
        double g = Double.MAX_VALUE, f;
        Node prev;
        Kind kind = Kind.WALK;
        int placed;
        boolean closed;
        Node(BlockPos p) { this.p = p; }
    }

    private static final double INF = 1e9;
    private static final int MAX_NODES = 14000;

    private final Bot bot;
    private final Vincent v;
    private Goal goal;
    private boolean modify;
    private Long2ObjectOpenHashMap<Node> nodes;
    private PriorityQueue<Node> open;
    private Node best;
    private double bestH;
    private int expanded, scaffold;
    private final Map<BlockState, Double> breakCost = new IdentityHashMap<>();
    private final Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
    private List<Node> path;
    private boolean partial;
    private int index, stuck, retries;
    private double lastBest;
    private BlockPos openedDoor;
    private boolean drowning;

    Nav(Bot bot) { this.bot = bot; this.v = bot.v; }

    /** For the log: what the last search and route looked like. */
    String debug() { return "nav[" + (path == null ? open == null ? "none" : "search " + expanded : index + "/" + path.size() + (partial ? " partial " : " ") + path.get(Math.min(index, path.size() - 1)).kind + " to " + path.get(Math.min(index, path.size() - 1)).p.toShortString()) + " stuck" + stuck + " retry" + retries + "]"; }

    public void reset() { goal = null; path = null; open = null; retries = 0; }

    /** Call every tick while travelling. Returns 0 while busy, 1 on arrival, -1 if there is no way. */
    public int go(Goal g, boolean allowModify) {
        if (g != goal) { reset(); goal = g; modify = allowModify; lastBest = Double.MAX_VALUE; }
        BlockPos feet = bot.feet();
        if (goal.at(feet) && (v.onGround() || v.isInWater() || v.onClimbable())) { path = null; open = null; return 1; }
        if (path == null) {
            if (open == null) { if (!v.onGround() && !v.isInWater() && !v.onClimbable() && !v.isInLava()) return 0; begin(feet); }
            int r = search();
            if (r == 0) return 0;
            if (r < 0) { open = null; return ++retries > 2 ? -1 : 0; }
        }
        return follow();
    }

    // ---- search ----

    private void begin(BlockPos start) {
        nodes = new Long2ObjectOpenHashMap<>();
        open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
        breakCost.clear();
        chunks.clear();
        scaffold = bot.inv.count(Bot::isScaffold);
        expanded = 0;
        drowning = v.isEyeInFluid(FluidTags.WATER);
        Node s = node(start);
        s.g = 0;
        s.f = goal.h(start);
        best = s;
        bestH = s.f;
        open.add(s);
    }

    private Node node(BlockPos p) { return nodes.computeIfAbsent(p.asLong(), k -> new Node(p.immutable())); }

    private int search() {
        long end = System.nanoTime() + 3_000_000L;
        while (!open.isEmpty() && expanded < MAX_NODES) {
            if ((expanded & 31) == 0 && System.nanoTime() > end) return 0;
            Node n = open.poll();
            if (n.closed) continue;
            n.closed = true;
            expanded++;
            if (goal.at(n.p)) return finish(n, false);
            double h = goal.h(n.p);
            if (h < bestH - 0.01) { bestH = h; best = n; }
            expand(n);
        }
        // No complete route: walk as far as possible if that brings us closer than last time.
        if (best.prev != null && bestH < lastBest - 1.5) { lastBest = bestH; return finish(best, true); }
        return -1;
    }

    private int finish(Node end, boolean part) {
        path = new ArrayList<>();
        for (Node n = end; n != null; n = n.prev) path.add(n);
        Collections.reverse(path);
        partial = part;
        index = 1;
        stuck = 0;
        open = null;
        nodes = null;
        return 1;
    }

    private void edge(Node from, BlockPos to, double cost, Kind kind, int place) {
        if (cost >= INF || !v.level().getWorldBorder().isWithinBounds(to)) return;
        Node n = node(to);
        double g = from.g + cost;
        if (n.closed || g >= n.g) return;
        n.g = g;
        n.f = g + goal.h(to) * 1.1;
        n.prev = from;
        n.kind = kind;
        n.placed = from.placed + place;
        open.add(n);
    }

    private void expand(Node n) {
        BlockPos p = n.p;
        boolean wet = water(p), climb = state(p).is(BlockTags.CLIMBABLE);
        boolean canPlace = modify && n.placed < scaffold;
        double head2 = clear(p.above(2), false);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos q = p.relative(d);
            double feet = clear(q, true), head = clear(q.above(), false);
            if (feet + head < INF) {
                double c = 1 + feet + head;
                if (supported(q)) edge(n, q, c + (water(q) ? 1.5 : 0) + trample(q), Kind.WALK, 0);
                else {
                    BlockPos low = q;
                    double extra = 0;
                    for (int i = 1; i <= 24; i++) {
                        low = low.below();
                        double cl = clear(low, true);
                        if (cl > 0) break;
                        if (supported(low)) {
                            if (i <= 3 || water(low)) edge(n, low, c + 0.6 * i + extra, Kind.DOWN, 0);
                            break;
                        }
                    }
                    if (canPlace && !wet && solid(p.below())) edge(n, q, c + 5, Kind.BRIDGE, 1);
                }
            }
            if (head2 < INF && (solid(q) || state(q).getFluidState().is(FluidTags.WATER)) && !tall(q)) {
                BlockPos u = q.above();
                double c = clear(u, true) + clear(u.above(), false) + head2;
                if (c < INF && supported(u)) edge(n, u, 2.2 + c, Kind.UP, 0);
            }
        }
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            BlockPos q = p.offset(dx, 0, dz);
            if (!supported(q) || blocked(q) || blocked(q.above())) continue;
            BlockPos a = p.offset(dx, 0, 0), b = p.offset(0, 0, dz);
            if (blocked(a) || blocked(a.above()) || blocked(b) || blocked(b.above())) continue;
            edge(n, q, 1.42 + (water(q) ? 1.5 : 0), Kind.DIAGONAL, 0);
        }
        if ((wet || climb) && head2 < INF) {
            BlockPos u = p.above();
            if (water(u) || state(u).is(BlockTags.CLIMBABLE) || wet) edge(n, u, 1.6 + head2, wet ? Kind.SWIM : Kind.CLIMB, 0);
        } else if (canPlace && head2 < INF && solid(p.below())) {
            edge(n, p.above(), 6 + head2, Kind.PILLAR, 1);
        }
        BlockPos down = p.below();
        double c = clear(down, true);
        if (c < INF) {
            if (water(down) || state(down).is(BlockTags.CLIMBABLE)) edge(n, down, 1.4 + c, water(down) ? Kind.SWIM : Kind.CLIMB, 0);
            else if (c > 0 && supported(down)) edge(n, down, 1.5 + c, Kind.DIG, 0);
        }
    }

    /** True if something blocks this cell without digging. */
    private boolean blocked(BlockPos p) { return clear(p, false) > 0; }

    private double trample(BlockPos p) { return state(p.below()).getBlock() instanceof FarmBlock ? 3 : 0; }

    private BlockState state(BlockPos p) {
        LevelChunk c = chunks.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(p), k -> v.serverLevel().getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4));
        return c == null ? Blocks.BEDROCK.defaultBlockState() : c.getBlockState(p);
    }

    private boolean water(BlockPos p) { return state(p).getFluidState().is(FluidTags.WATER); }

    private VoxelShape shape(BlockState s, BlockPos p) { return s.getCollisionShape(v.level(), p); }

    private boolean tall(BlockPos p) { VoxelShape s = shape(state(p), p); return !s.isEmpty() && s.max(Direction.Axis.Y) > 1; }

    private boolean solid(BlockPos p) {
        BlockState s = state(p);
        if (s.is(Blocks.MAGMA_BLOCK) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.CACTUS)) return false;
        VoxelShape sh = shape(s, p);
        return !sh.isEmpty() && sh.max(Direction.Axis.Y) <= 1 && sh.max(Direction.Axis.Y) > 0.5;
    }

    private boolean supported(BlockPos p) {
        if (water(p) || state(p).is(BlockTags.CLIMBABLE)) return true;
        VoxelShape own = shape(state(p), p);
        return solid(p.below()) || !own.isEmpty() && own.max(Direction.Axis.Y) <= 0.5;
    }

    static boolean hazardous(BlockState s) {
        return s.getFluidState().is(FluidTags.LAVA) || s.is(BlockTags.FIRE) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.WITHER_ROSE)
            || s.is(Blocks.COBWEB) || s.is(Blocks.POWDER_SNOW) || s.is(BlockTags.PORTALS) || s.is(BlockTags.CAMPFIRES);
    }

    /** 0 if a body can pass, the digging cost if a natural block is in the way, INF otherwise. */
    private double clear(BlockPos p, boolean feet) {
        BlockState s = state(p);
        if (s.isAir()) return 0;
        if (hazardous(s)) return INF;
        if (passable(v.serverLevel(), s, p, feet)) return 0;
        if (!modify || !Bot.natural(s) || s.hasBlockEntity()) return INF;
        for (Direction d : Direction.values()) {
            if (d == Direction.DOWN) continue;
            BlockState o = state(p.relative(d));
            if (!o.getFluidState().isEmpty() && !(drowning && o.getFluidState().is(FluidTags.WATER))) return INF;
            if (d == Direction.UP && o.getBlock() instanceof FallingBlock) return INF;
        }
        return breakCost.computeIfAbsent(s, k -> bot.breakTicks(k, p) / 4.0 + 0.8);
    }

    static boolean passable(ServerLevel level, BlockState s, BlockPos p, boolean feet) {
        if (s.getBlock() instanceof DoorBlock door) return door.type().canOpenByHand() || s.getValue(DoorBlock.OPEN);
        if (s.getBlock() instanceof FenceGateBlock) return true;
        VoxelShape sh = s.getCollisionShape(level, p);
        return sh.isEmpty() || feet && sh.max(Direction.Axis.Y) <= 0.5;
    }

    // ---- following ----

    private int follow() {
        if (index >= path.size()) {
            boolean again = partial;
            path = null;
            if (again) return 0;
            if (goal.at(bot.feet())) return 1;
            return ++retries > 4 ? -1 : 0;
        }
        Node to = path.get(index), from = path.get(index - 1);
        ServerLevel level = v.serverLevel();
        Vec3 at = v.position();
        BlockPos feet = bot.feet();
        double dx = to.p.getX() + 0.5 - at.x, dz = to.p.getZ() + 0.5 - at.z, flat = Math.sqrt(dx * dx + dz * dz);

        boolean vertical = to.kind == Kind.PILLAR || to.kind == Kind.DIG;
        if (feet.equals(to.p) && flat < (vertical || index == path.size() - 1 ? 0.4 : 0.55) && (v.onGround() || v.isInWater() || v.onClimbable())) {
            closeDoorBehind();
            index++;
            stuck = 0;
            return index >= path.size() ? follow() : 0;
        }
        if (++stuck > 100 || flat > 3.5 || at.y < Math.min(to.p.getY(), from.p.getY()) - 1.5) {
            path = null;
            return ++retries > 6 ? -1 : 0;
        }

        // Dig out what is in the way.
        List<BlockPos> need = new ArrayList<>(4);
        if (to.kind == Kind.UP || to.kind == Kind.PILLAR || to.kind == Kind.SWIM) need.add(from.p.above(2));
        for (int y = Math.max(to.p.getY() + 1, to.kind == Kind.DOWN ? from.p.getY() + 1 : 0); y >= to.p.getY(); y--)
            if (y - to.p.getY() < 6) need.add(new BlockPos(to.p.getX(), y, to.p.getZ()));
        for (BlockPos b : need) {
            BlockState s = level.getBlockState(b);
            if (s.isAir() || passable(level, s, b, b.equals(to.p))) { door(level, s, b); continue; }
            if (!modify || !Bot.natural(s) || bot.mine(b) < 0) { path = null; return ++retries > 6 ? -1 : 0; }
            stuck = Math.min(stuck, 40);
            return 0;
        }

        if (to.kind == Kind.BRIDGE && level.getBlockState(to.p.below()).canBeReplaced()) {
            bot.lookAt(Vec3.atCenterOf(to.p.below()));
            v.setShiftKeyDown(true);
            Direction d = Direction.getNearest(to.p.getX() - from.p.getX(), 0, to.p.getZ() - from.p.getZ());
            if (!bot.placeAgainst(from.p.below(), d, Bot::isScaffold)) { path = null; return ++retries > 6 ? -1 : 0; }
            return 0;
        }
        if (to.kind == Kind.PILLAR) {
            bot.lookAt(Vec3.atBottomCenterOf(from.p));
            if (flat > 0.25) { bot.walk(to.p.getX() + 0.5, to.p.getZ() + 0.5, false); return 0; }
            if (v.onGround()) bot.jump();
            else if (at.y > from.p.getY() + 1.0 && level.getBlockState(from.p).canBeReplaced()) bot.placeAgainst(from.p.below(), Direction.UP, Bot::isScaffold);
            return 0;
        }

        boolean far = index + 3 < path.size() && to.kind != Kind.UP && !v.isInWater();
        bot.walk(to.p.getX() + 0.5, to.p.getZ() + 0.5, far && v.getFoodData().getFoodLevel() > 6);
        if (v.isInWater()) {
            if (to.p.getY() >= feet.getY() || v.getAirSupply() < 100) bot.jump();
        } else if (to.p.getY() > at.y + 0.6 && v.onGround() && flat < 1.6) bot.jump();
        else if (v.onClimbable() && to.p.getY() > at.y) bot.jump();
        else if (v.horizontalCollision && stuck > 15 && v.onGround()) bot.jump();
        return 0;
    }

    private void door(ServerLevel level, BlockState s, BlockPos b) {
        if (v.distanceToSqr(Vec3.atCenterOf(b)) > 5) return;
        if (s.getBlock() instanceof DoorBlock door && !s.getValue(DoorBlock.OPEN) && door.type().canOpenByHand()) {
            door.setOpen(v, level, s, b, true);
            openedDoor = b;
        } else if (s.getBlock() instanceof FenceGateBlock && !s.getValue(FenceGateBlock.OPEN)) {
            level.setBlock(b, s.setValue(FenceGateBlock.OPEN, true), 10);
            openedDoor = b;
        }
    }

    private void closeDoorBehind() {
        if (openedDoor == null || v.distanceToSqr(Vec3.atCenterOf(openedDoor)) < 2.2) return;
        BlockState s = v.level().getBlockState(openedDoor);
        if (s.getBlock() instanceof DoorBlock door) door.setOpen(v, v.level(), s, openedDoor, false);
        else if (s.getBlock() instanceof FenceGateBlock) v.level().setBlock(openedDoor, s.setValue(FenceGateBlock.OPEN, false), 10);
        openedDoor = null;
    }
}
