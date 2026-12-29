package vincent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.Tags;

import java.util.Comparator;
import java.util.function.Predicate;

/** Drives the body: reflexes first (danger, food), then the current task, then idle behaviour. */
public final class Bot {
    public enum Mode { FREE, FOLLOW, STAY }

    public final Vincent v;
    public final Inv inv;
    public final Nav nav;
    public final Progress progress;
    public Mode mode = Mode.FREE;
    private Task task;
    private boolean taskFromOwner;
    private String taskNote = "";
    private int idle, ticks;
    private final Task.Follow follow;

    // mining
    private BlockPos digging;
    private float digProgress;
    private boolean dugThisTick;

    // combat and food
    private LivingEntity enemy;
    private Nav.Goal chase;
    private int fleeing;
    private final java.util.Set<String> upgrades = new java.util.HashSet<>();
    private int bragged = -9999;
    private boolean eating, surfacing;
    /** Any spot where the head is out of the water. */
    private final Nav.Goal AIR = new Nav.Goal() {
        public boolean at(BlockPos p) { return v.level().getFluidState(p.above()).isEmpty() && Nav.passable(v.serverLevel(), v.level().getBlockState(p.above()), p.above(), false); }
        public double h(BlockPos p) { return 0; }
    };
    boolean cannotReach;

    Bot(Vincent v) {
        this.v = v;
        inv = new Inv(v);
        nav = new Nav(this);
        progress = new Progress(this);
        follow = new Task.Follow(this);
    }

    // ---- main loop ----

    void tick() {
        ticks++;
        v.xxa = 0;
        v.zza = 0;
        v.setJumping(false);
        v.setShiftKeyDown(false);
        v.setSprinting(false);
        dugThisTick = false;
        if (held != null && --holdFor <= 0) release();
        if (judged != null && ticks >= judgeAt) verdict();
        try {
            if (v.isSleeping()) { if (!shouldSleep()) v.stopSleepInBed(true, true); return; }
            if (Powers.ON && ticks % 100 == 0) { String up = Powers.upgrade(v); if (up != null && upgrades.add(up) && ticks - bragged > 1200) { bragged = ticks; VincentMod.brain.event("You unlocked a new power: " + up + ".", 1, "Ooh, I unlocked " + up + "!"); } }
            if (ticks % 40 == 0) { inv.wearBestArmor(); if (inv.freeSlots() < 4) inv.dropJunk(); }
            if (!reflexes()) work();
        } catch (Exception e) {
            VincentMod.LOG.error("Vincent's task '{}' failed", taskName(), e);
            endTask(false, "something went wrong");
        }
        if (!dugThisTick && digging != null) stopDigging();
    }

    /** Until when he stays on the ground after being told to land. */
    int walkUntil;

    private void work() {
        ServerPlayer owner = owner();
        if (!(task instanceof Task.Fly) && Powers.flying(v)) {
            // Nothing to fly for any more: come down first.
            Powers.steer(v, false, false);
            v.setShiftKeyDown(true);
            if (!v.level().noCollision(v, v.getBoundingBox().move(0, -1.6, 0))) { Powers.fly(v, false); v.fallDistance = 0; }
            return;
        }
        if (task != null) {
            if (!taskFromOwner && owner != null && (owner.level() != v.level() || owner.distanceTo(v) > VincentMod.LEASH.get() * 2)) {
                progress.failed(taskNote);
                endTaskQuietly();
                return;
            }
            if (!taskFromOwner && !(task instanceof Task.Shelter) && ticks % 40 == 0 && badNight()) {
                nav.reset();
                start(new Task.Shelter(this), "hide until morning", false);
                return;
            }
            int r = task.run();
            if (r != 0) endTask(r > 0, task.why);
            return;
        }
        idle++;
        if (owner != null && shouldSleep() && owner.isSleeping() && goToBed()) return;
        boolean far = owner != null && (owner.level() != v.level() || owner.distanceTo(v) > (mode == Mode.FREE ? VincentMod.LEASH.get() : 6));
        if (mode == Mode.STAY || owner == null) { glance(owner); return; }
        if (Powers.ON && v.tickCount > walkUntil && (mode == Mode.FOLLOW || far) && owner.level() == v.level() && Powers.canFly(v) && (Powers.flying(owner) || owner.getAbilities().flying || owner.distanceTo(v) > 24)) { start(new Task.Fly(this, null), "fly after your friend", false); return; }
        if (mode == Mode.FOLLOW || far || follow.busy) { follow.run(); return; }
        if (badNight()) { start(new Task.Shelter(this), "hide until morning", false); return; }
        if (lostStuff != null && !v.level().isNight()) { recover(); return; }
        if (v.getHealth() < 8 && v.getFoodData().getFoodLevel() < 18 && inv.foodPoints() == 0 && owner.distanceTo(v) > 8 && !v.level().isNight()) {
            follow.busy = true;
            VincentMod.brain.event("You are hurt and have nothing to eat, so you walk to your friend. Ask for food.", 1, "I'm half dead and got no food. Can you spare some?");
            return;
        }
        glance(owner);
        if (idle > 200 && VincentMod.know.ready()) {
            idle = 0;
            Progress.Step s = progress.next();
            if (s != null) {
                start(s.task(), s.note(), false);
                VincentMod.brain.event("You decided on your own to " + s.note() + ".", 0.5f, "I'm gonna " + s.note() + ".");
            } else if (owner.distanceTo(v) > 8) follow.busy = true;
        }
    }

    /** Out in the open at night, badly armored and alone. */
    private boolean badNight() {
        ServerPlayer o = owner();
        return v.level().isNight() && v.level().dimensionType().hasSkyLight() && v.getArmorValue() < 12 && v.level().canSeeSky(feet().above()) && (o == null || o.level() != v.level() || o.distanceTo(v) > 24);
    }

    private void glance(ServerPlayer owner) {
        if (owner != null && owner.level() == v.level() && owner.distanceTo(v) < 8 && ticks / 60 % 3 != 0) lookAt(owner.getEyePosition());
    }

    public void start(Task t, String note, boolean fromOwner) {
        nav.reset();
        task = t;
        taskNote = note;
        taskFromOwner = fromOwner;
        idle = 0;
        VincentMod.LOG.info("Vincent starts: {}", note);
    }

    public void endTaskQuietly() { release(); if (Powers.flying(v)) Powers.steer(v, false, false); task = null; taskNote = ""; nav.reset(); follow.busy = false; idle = 0; }

    private void endTask(boolean ok, String why) {
        String note = taskNote;
        boolean owner = taskFromOwner;
        endTaskQuietly();
        VincentMod.LOG.info("Vincent {}: {} {}", ok ? "finished" : "failed", note, why);
        if (!ok) progress.failed(note);
        if (owner || !ok) VincentMod.brain.event(ok ? "You finished: " + note + "." : "You could not " + note + " because " + why + ".",
            owner ? 1 : 0.4f, ok ? "Done! (" + note + ")" : "Couldn't " + note + ": " + why + ".");
    }

    public String taskName() { return task == null ? mode == Mode.FOLLOW ? "following your friend" : mode == Mode.STAY ? "waiting here" : "nothing special" : taskNote + " (" + task.describe() + ")"; }
    public boolean busy() { return task != null; }
    public boolean busyForOwner() { return task != null && taskFromOwner; }

    // ---- reflexes ----

    private boolean reflexes() {
        if (v.isInLava()) { v.setJumping(true); v.zza = 1; }
        if (surfacing || v.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) && v.getAirSupply() < 160) {
            surfacing = v.getAirSupply() < v.getMaxAirSupply() - 20;
            if (nav.go(AIR, true) < 0) nav.reset();
            if (v.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) v.setJumping(true);
            return true;
        }
        if (v.isUsingItem() && eating) return true;
        eating = false;
        if (enemy == null || !enemy.isAlive() || enemy.level() != v.level() || enemy.distanceTo(v) > 20 || ticks % 10 == 0) enemy = findEnemy();
        if (enemy != null) {
            if (enemy instanceof Creeper c && c.getSwellDir() > 0 && c.distanceTo(v) < 6 || v.getHealth() < 7 && !(enemy instanceof net.minecraft.world.entity.monster.RangedAttackMob && enemy.distanceTo(v) < 7)) fleeing = 30;
            if (fleeing > 0) { fleeing--; flee(enemy); return true; }
            attack(enemy);
            return true;
        }
        int food = v.getFoodData().getFoodLevel();
        if (food <= 14 || food < 20 && v.getHealth() < v.getMaxHealth() - 4) {
            int s = inv.bestFood(v.getHealth() < 6);
            if (s >= 0) {
                inv.holdSlot(s);
                v.startUsingItem(InteractionHand.MAIN_HAND);
                eating = v.isUsingItem();
                return eating;
            }
        }
        return false;
    }

    private LivingEntity findEnemy() {
        ServerPlayer owner = owner();
        return v.level().getEntitiesOfClass(Mob.class, v.getBoundingBox().inflate(16, 6, 16), m -> {
            if (!m.isAlive() || m.isInvulnerable()) return false;
            LivingEntity t = m.getTarget();
            if (t == v) return true;
            if (owner != null && t == owner && VincentMod.DEFEND.get()) return true;
            return m == v.getLastHurtByMob() && v.tickCount - v.getLastHurtByMobTimestamp() < 100 && m instanceof Enemy;
        }).stream().filter(m -> m.distanceTo(v) < 5 || m.hasLineOfSight(v)).min(Comparator.comparingDouble(m -> m.distanceToSqr(v))).orElse(null);
    }

    /** Chase and hit; returns true once the target is gone. */
    boolean attack(LivingEntity e) {
        cannotReach = false;
        if (Powers.flying(v)) Powers.steer(v, e.distanceTo(v) > 3 && held == null, v.horizontalCollision);
        if (!e.isAlive() || e.isRemoved()) return true;
        inv.holdWeapon();
        double d = Math.sqrt(e.getBoundingBox().distanceToSqr(v.getEyePosition()));
        boolean guard = v.getOffhandItem().getItem() instanceof net.minecraft.world.item.ShieldItem && d > 3.2 && d < 16 && e instanceof net.minecraft.world.entity.monster.RangedAttackMob && v.hasLineOfSight(e);
        if (d < 24 && blast(e, d)) return false;
        if (guard && !v.isUsingItem()) v.startUsingItem(InteractionHand.OFF_HAND);
        else if (!guard && v.isUsingItem()) v.stopUsingItem();
        if (d < 5 && v.hasLineOfSight(e)) {
            lookAt(e.getBoundingBox().getCenter());
            // Hit a creeper, then step back while the next swing charges.
            if (e instanceof Creeper && d < 4 && v.getAttackStrengthScale(0.5f) < 0.8f) v.zza = -1;
            else if (d > 2.2) {
                v.zza = 1;
                v.setSprinting(d > 3.5);
                if (v.horizontalCollision && v.onGround() || v.isInWater()) jump();
            } else if (ticks / 25 % 2 == 0) v.xxa = 0.5f; else v.xxa = -0.5f;
            if (d <= 2.9 && v.getAttackStrengthScale(0.5f) >= 0.95f) {
                float before = e.getHealth();
                v.attack(e);
                if (victim == e) victimHealth -= Math.max(0, before - e.getHealth()); // the fist did that, not the power
                v.swing(InteractionHand.MAIN_HAND, true);
            }
        } else {
            BlockPos t = e.blockPosition();
            if (chase == null || !chase.at(t) || ticks % 40 == 0) chase = Nav.near(t, 2);
            if (nav.go(chase, true) < 0) { nav.reset(); cannotReach = true; }
        }
        return false;
    }

    private void flee(LivingEntity from) {
        ServerPlayer owner = owner();
        Vec3 away = v.position().subtract(from.position()).multiply(1, 0, 1).normalize();
        if (owner != null && owner.level() == v.level() && owner.distanceTo(v) > 4 && owner.distanceTo(v) < 30) {
            Vec3 to = owner.position().subtract(v.position()).multiply(1, 0, 1).normalize();
            if (to.dot(away) > -0.2) away = away.add(to).normalize();
        }
        Vec3 t = v.position().add(away.scale(4));
        walk(t.x, t.z, v.getFoodData().getFoodLevel() > 6);
        if (v.horizontalCollision && v.onGround() || v.isInWater()) jump();
    }

    // ---- body controls ----

    BlockPos feet() { return BlockPos.containing(v.getX(), v.getY() + 0.15, v.getZ()); }

    void jump() { v.setJumping(true); }

    private void turn(float yaw, float pitch, float speed) {
        float y = Mth.approachDegrees(v.getYRot(), yaw, speed);
        v.setYRot(y);
        v.setYHeadRot(y);
        v.setXRot(Mth.approach(v.getXRot(), pitch, speed));
    }

    void walk(double x, double z, boolean sprint) {
        double dx = x - v.getX(), dz = z - v.getZ(), d = Math.sqrt(dx * dx + dz * dz);
        if (d < 0.05) return;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        turn(yaw, 8, 45);
        if (Math.abs(Mth.wrapDegrees(yaw - v.getYRot())) < 40) {
            v.zza = d < 0.35 ? 0.4f : 1;
            v.setSprinting(sprint);
        }
    }

    void lookAt(Vec3 p) {
        Vec3 e = v.getEyePosition();
        double dx = p.x - e.x, dy = p.y - e.y, dz = p.z - e.z, h = Math.sqrt(dx * dx + dz * dz);
        turn(h < 0.01 ? v.getYRot() : (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90, (float) -(Mth.atan2(dy, h) * Mth.RAD_TO_DEG), 40);
    }

    // ---- surroundings ----

    private java.util.Set<net.minecraft.world.level.block.Block> around = java.util.Set.of();
    private int aroundAt = -1000;

    java.util.Set<net.minecraft.world.level.block.Block> around() {
        if (ticks - aroundAt > 100) { aroundAt = ticks; around = Finder.around(v.serverLevel(), feet()); }
        return around;
    }

    void lookAround() { aroundAt = -1000; }

    private final java.util.Map<net.minecraft.world.item.Item, Double> costs = new java.util.HashMap<>();
    private java.util.Set<net.minecraft.world.item.Item> bag = java.util.Set.of();
    private int costsAt = -1000, costTick;
    private long costTime;

    /**
     * What an item costs from here: things that grow or lie nearby are cheap, others need a trip. Every item is worked out once and
     * kept for two seconds, and there is a time limit per tick, because big modpacks have recipes that lead everywhere.
     */
    double costHere(net.minecraft.world.item.Item i, int depth) {
        if (ticks - costsAt > 40) {
            costsAt = ticks;
            costs.clear();
            bag = new java.util.HashSet<>();
            for (ItemStack s : inv.all()) if (!s.isEmpty()) bag.add(s.getItem());
        }
        if (bag.contains(i)) return 0.1;
        Double known = costs.get(i);
        if (known != null) return known;
        Knowledge k = VincentMod.know;
        double c = k.costOf(i);
        if (costTick != ticks) { costTick = ticks; costTime = System.nanoTime(); }
        if (c >= 1e8 || depth > 3 || System.nanoTime() - costTime > 8_000_000L) return c;
        costs.put(i, c); // also stops loops such as ingot - block - ingot
        double best = 1e9;
        var src = k.sources.getOrDefault(i, java.util.List.of()).stream().filter(b -> k.usable(i, b)).toList();
        if (!src.isEmpty()) best = k.sourceCost(i) * (src.stream().anyMatch(around()::contains) ? 1 : 4);
        if (k.mobs.containsKey(i)) best = Math.min(best, k.sourceCost(i));
        for (var set : java.util.List.of(k.recipes, k.machines)) for (Knowledge.Rec r : set.getOrDefault(i, java.util.List.of())) {
            double sum = r.kind() == Knowledge.Kind.SMELT ? 3 : r.kind() == Knowledge.Kind.MACHINE ? 60 : 1;
            for (var g : r.in()) {
                double m = 1e9;
                ItemStack[] opts = g.getItems();
                for (int n = 0; n < opts.length && n < 24; n++) if (!opts[n].is(i)) m = Math.min(m, costHere(opts[n].getItem(), depth + 1));
                sum += m;
            }
            best = Math.min(best, sum / r.count());
        }
        costs.put(i, best);
        return best;
    }

    /** The kind of log (or its planks) that is at hand here. */
    net.minecraft.world.item.Item local(net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag, net.minecraft.world.item.Item other) {
        return BuiltInRegistries.ITEM.getTag(tag).stream().flatMap(t -> t.stream()).map(h -> h.value()).filter(i -> !Knowledge.name(i).contains("stripped") && !Knowledge.name(i).endsWith("wood"))
            .min(Comparator.comparingDouble(i -> costHere(i, 0))).orElse(other);
    }

    // ---- blocks ----

    static boolean isScaffold(ItemStack s) {
        return s.is(Items.DIRT) || s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.NETHERRACK) || s.is(Items.ANDESITE)
            || s.is(Items.DIORITE) || s.is(Items.GRANITE) || s.is(Items.TUFF) || s.is(Items.BLACKSTONE) || s.is(Items.END_STONE);
    }

    /** Terrain Vincent may dig through; anything that looks built by a player is left alone. */
    static boolean natural(BlockState s) {
        return s.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) || s.is(BlockTags.NETHER_CARVER_REPLACEABLES) || s.is(BlockTags.LEAVES) || s.is(BlockTags.DIRT)
            || s.is(BlockTags.SNOW) || s.is(Tags.Blocks.ORES) || s.is(Tags.Blocks.STONE) || s.is(Tags.Blocks.GRAVEL) || s.is(Tags.Blocks.SAND)
            || s.is(Tags.Blocks.END_STONES) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.CLAY) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.COBBLESTONE) && false;
    }

    double breakTicks(BlockState s, BlockPos p) {
        float hard = s.getDestroySpeed(v.level(), p);
        if (hard < 0) return 1e9;
        int t = inv.bestTool(s);
        double speed = t < 0 ? 1 : Math.max(1, inv.raw().items.get(t).getDestroySpeed(s));
        return Math.max(1, hard * (inv.canHarvest(s) ? 30 : 100) / speed);
    }

    /** Dig at a block. 0 = busy, 1 = gone, -1 = impossible. */
    int mine(BlockPos p) {
        ServerLevel level = v.serverLevel();
        BlockState s = level.getBlockState(p);
        if (s.isAir() || s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) { stopDigging(); return 1; }
        if (s.getDestroySpeed(level, p) < 0 || v.getEyePosition().distanceToSqr(Vec3.atCenterOf(p)) > 36) return -1;
        if (!p.equals(digging)) {
            stopDigging();
            digging = p.immutable();
            int t = inv.bestTool(s);
            if (t >= 0) inv.holdSlot(t);
        }
        dugThisTick = true;
        lookAt(Vec3.atCenterOf(p));
        digProgress += s.getDestroyProgress(v, level, p);
        if (ticks % 5 == 0) {
            v.swing(InteractionHand.MAIN_HAND, true);
            level.playSound(null, p, s.getSoundType(level, p, v).getHitSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.25f, 0.5f);
        }
        if (digProgress >= 1) {
            stopDigging();
            v.gameMode.destroyBlock(p);
            return level.getBlockState(p) == s ? -1 : 1;
        }
        level.destroyBlockProgress(v.getId(), p, (int) (digProgress * 10));
        return 0;
    }

    private void stopDigging() {
        if (digging != null) v.level().destroyBlockProgress(v.getId(), digging, -1);
        digging = null;
        digProgress = 0;
    }

    void emptyHand() {
        if (v.getMainHandItem().isEmpty()) return;
        for (int i = 0; i < 9; i++) if (inv.raw().items.get(i).isEmpty()) { inv.raw().selected = i; return; }
        int free = inv.raw().getFreeSlot();
        if (free >= 0) { inv.raw().items.set(free, v.getMainHandItem()); inv.raw().items.set(inv.raw().selected, ItemStack.EMPTY); }
    }

    // ---- superpowers ----

    private Powers.Power held;
    private int holdFor, powerPause;

    /** Use a power; held ones are released after a while. */
    void use(Powers.Power p, int ticks) {
        release();
        if (p.emptyHand()) emptyHand();
        Powers.press(v, p, true);
        if (p.press() == Powers.Press.HOLD || p.press() == Powers.Press.TOGGLE && p.offensive()) { held = p; holdFor = ticks; }
        else Powers.press(v, p, false);
    }

    void release() {
        if (held == null) return;
        // A toggle is switched off by pressing it again.
        if (held.press() == Powers.Press.TOGGLE) { for (Powers.Power now : Powers.usable(v)) if (now.id().equals(held.id()) && now.on()) Powers.press(v, now, true); }
        else Powers.press(v, held, false);
        held = null;
    }

    boolean usingPower() { return held != null; }

    private final java.util.Map<String, Integer> picked = new java.util.HashMap<>();
    private Powers.Power judged;
    private LivingEntity victim;
    private float victimHealth;
    private int judgeAt;

    /** Remember how much a power hurts, so that he learns what works in every add-on. */
    private void judge(Powers.Power p, LivingEntity e) {
        verdict();
        judged = p;
        victim = e;
        victimHealth = e.getHealth() + e.getAbsorptionAmount();
        judgeAt = ticks + 45;
    }

    private void verdict() {
        if (judged == null) return;
        Library.Effect x = VincentMod.brain.library.effects().computeIfAbsent(judged.key(), k -> new Library.Effect());
        x.uses++;
        x.damage += Math.max(0, victimHealth - (victim.isAlive() ? victim.getHealth() + victim.getAbsorptionAmount() : 0));
        judged = null;
        victim = null;
        VincentMod.brain.library.dirty = true;
    }

    private int baseAt = -1000;
    private boolean base;

    /** Something built is close by. */
    private boolean nearBase() {
        if (ticks - baseAt > 200) {
            baseAt = ticks;
            base = Finder.nearest(v.serverLevel(), feet(), s -> s.is(BlockTags.BEDS) || s.is(BlockTags.DOORS) || s.is(Blocks.CHEST) || s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.FURNACE), 28, 14, x -> true) != null;
        }
        return base;
    }

    /** Blast the enemy if there is a power for it. Returns true while that keeps him busy. */
    private boolean blast(LivingEntity e, double d) {
        if (!Powers.ON) return false;
        if (held != null) { lookAt(e.getBoundingBox().getCenter()); return true; }
        if (powerPause > 0) { powerPause--; return false; }
        if (ticks % 5 != 0 || !v.hasLineOfSight(e)) return false;
        ServerPlayer o = owner();
        boolean friend = o != null && o.level() == v.level(), base = nearBase();
        // Never through the player, and nothing that wrecks the terrain at home or next to him.
        if (friend && o.getBoundingBox().inflate(0.8).clip(v.getEyePosition(), e.getBoundingBox().getCenter()).isPresent()) return false;
        boolean careful = base || friend && o.distanceTo(e) < 8;
        java.util.List<Powers.Power> all = Powers.usable(v).stream().filter(x -> x.attack() > 0 && !x.cooling() && (!x.on() || x.press() != Powers.Press.TOGGLE) && d <= x.range() && !(careful && x.destroys())).toList();
        // Better powers more often, but not always the same one.
        Powers.Power p = all.stream().max(Comparator.comparingDouble(x -> x.attack() * (0.5 + v.getRandom().nextDouble()))).orElse(null);
        if (p == null || v.getRandom().nextInt(6) == 0) {
            // Get another attack ready, for add-ons where you select one first.
            Powers.Power pick = Powers.usable(v).stream().filter(x -> x.picksAttack() && !x.cooling() && ticks - picked.getOrDefault(x.key(), -9999) > 400 && !(careful && x.destroys())).findAny().orElse(null);
            if (pick != null) { picked.put(pick.key(), ticks); VincentMod.LOG.info("Vincent gets {} ready", pick.name()); use(pick, 1); powerPause = 6; return false; }
        }
        if (p == null) { powerPause = 10; return false; }
        lookAt(e.getBoundingBox().getCenter());
        Vec3 to = e.getBoundingBox().getCenter().subtract(v.getEyePosition()).normalize();
        if (v.getLookAngle().dot(to) < 0.985) return true;
        VincentMod.LOG.info("Vincent uses {} on {}", p.name(), e.getName().getString());
        use(p, 30);
        judge(p, e);
        powerPause = p.skill() ? 25 : 40;
        return true;
    }

    boolean placeAgainst(BlockPos base, Direction face, Predicate<ItemStack> item) {
        if (!inv.hold(item)) return false;
        Vec3 hit = Vec3.atCenterOf(base).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        v.setShiftKeyDown(true);
        var r = v.gameMode.useItemOn(v, v.level(), v.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, base, false));
        v.setShiftKeyDown(false);
        if (r.consumesAction()) v.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    /** Place a block at p using any neighbour as support. */
    boolean placeAt(BlockPos p, Predicate<ItemStack> item) {
        Level l = v.level();
        BlockState before = l.getBlockState(p);
        for (Direction d : new Direction[]{Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP}) {
            BlockPos n = p.relative(d);
            BlockState s = l.getBlockState(n);
            if (s.canBeReplaced() || s.getCollisionShape(l, n).isEmpty()) continue;
            lookAt(Vec3.atCenterOf(p));
            placeAgainst(n, d.getOpposite(), item);
            if (l.getBlockState(p) != before) return true;
        }
        return false;
    }

    /** The natural block between the eyes and p, or null if p itself is visible. */
    BlockPos obstacle(BlockPos p) {
        BlockHitResult r = v.level().clip(new ClipContext(v.getEyePosition(), Vec3.atCenterOf(p), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, v));
        if (r.getType() == HitResult.Type.MISS || r.getBlockPos().equals(p)) return null;
        return natural(v.level().getBlockState(r.getBlockPos())) ? r.getBlockPos() : null;
    }

    // ---- sleep ----

    private boolean shouldSleep() { return v.level().dimensionType().bedWorks() && (v.level().isNight() || v.level().isThundering()); }

    private boolean goToBed() {
        BlockPos bed = Finder.nearest(v.serverLevel(), feet(), s -> s.getBlock() instanceof BedBlock && !s.getValue(BedBlock.OCCUPIED) && s.getValue(BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD, 12, 5, p -> true);
        if (bed == null || !v.blockPosition().closerThan(bed, 3)) return false;
        return v.startSleepInBed(bed).right().isPresent();
    }

    // ---- social ----

    public ServerPlayer owner() {
        for (ServerPlayer p : v.server.getPlayerList().getPlayers()) if (p != v && !(p instanceof Vincent) && !p.isRemoved()) return p;
        return null;
    }

    void onDeath(DamageSource src, BlockPos where, ResourceKey<Level> dim) {
        endTaskQuietly();
        enemy = null;
        VincentMod.brain.memory.lastDeath = where.getX() + " " + where.getY() + " " + where.getZ() + " in " + dim.location().getPath();
        VincentMod.brain.event("You just died: " + src.getLocalizedDeathMessage(v).getString() + ". Your stuff dropped at " + VincentMod.brain.memory.lastDeath + ".", 1, "Oof. That one's on me.");
        if (!v.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)) lostStuff = GlobalSpot.of(dim, where);
    }

    record GlobalSpot(ResourceKey<Level> dim, BlockPos pos) { static GlobalSpot of(ResourceKey<Level> d, BlockPos p) { return new GlobalSpot(d, p.immutable()); } }
    private GlobalSpot lostStuff;

    void onRespawn() {
        if (!v.level().isNight()) recover();
    }

    private void recover() {
        GlobalSpot l = lostStuff;
        lostStuff = null;
        if (l != null && l.dim == v.level().dimension() && l.pos.closerThan(v.blockPosition(), 150))
            start(new Task.Recover(this, l.pos), "get your stuff back from where you died", false);
    }

    static Vec3 safeSpotNear(ServerLevel l, BlockPos c) {
        for (int r = 2; r < 8; r++) for (int i = 0; i < 16; i++) {
            int x = c.getX() + (int) Math.round(Math.cos(i * Math.PI / 8) * r), z = c.getZ() + (int) Math.round(Math.sin(i * Math.PI / 8) * r);
            for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                BlockPos p = new BlockPos(x, c.getY() + dy, z);
                if (l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP) && l.getBlockState(p).getCollisionShape(l, p).isEmpty() && l.getFluidState(p).isEmpty()
                    && !Nav.hazardous(l.getBlockState(p)) && l.getBlockState(p.above()).getCollisionShape(l, p.above()).isEmpty()) return Vec3.atBottomCenterOf(p);
            }
        }
        return null;
    }
}
