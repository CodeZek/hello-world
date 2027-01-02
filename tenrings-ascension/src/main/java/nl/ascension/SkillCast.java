package nl.ascension;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Serverkant van een skill: timing, schade en elementeffecten. De client tekent dezelfde tijdlijn. */
@Mod.EventBusSubscriber(modid = Ascension.ID)
public final class SkillCast {
    private static final List<SkillCast> ACTIVE = new ArrayList<>();
    private static final double RANGE = 42;
    private static int serial;

    final int id = ++serial;
    final ServerLevel level;
    final LivingEntity caster;
    final RingType ring;
    final Vec3 origin, target;
    final int rank;
    private final float power;
    private int age;
    private int impact;
    private boolean hit;

    private SkillCast(LivingEntity caster, RingType ring, Vec3 target, int rank, float power) {
        this.level = (ServerLevel) caster.level();
        this.caster = caster;
        this.ring = ring;
        this.origin = caster.position();
        this.target = target;
        this.rank = rank;
        this.power = power;
    }

    static void request(ServerPlayer p, RingType ring) {
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping() || busy(p) || Ascended.transforming(p)) return;
        if (Progress.get(p) <= ring.ordinal()) {
            p.displayClientMessage(Component.translatable("ascension.locked"), true);
            return;
        }
        int wait = Progress.cooldown(p, ring.ordinal());
        if (wait > 0) {
            p.displayClientMessage(Component.translatable("ascension.cooldown", (wait + 19) / 20), true);
            return;
        }
        // Kort na de partner-ring smelten de twee samen tot één grotere skill.
        RingType fusion = Progress.combo(p, ring), cast = fusion == null ? ring : fusion;
        Progress.closeCombo(p);
        Progress.startCooldown(p, ring, cast.duration);
        if (fusion != null) Progress.startCooldown(p, ring.partner(), cast.duration);
        int level = Progress.level(p, cast);
        boolean form = Ascended.active(p);
        // In de Ascended-vorm zie je altijd de meesterversie.
        start(p, cast, aim(p), form ? Levels.MAX : level, Levels.damage(level) * (form ? Ascended.POWER : 1));
    }

    static SkillCast start(LivingEntity caster, RingType ring, Vec3 target, int rank, float power) {
        SkillCast c = new SkillCast(caster, ring, target, rank, power);
        ACTIVE.add(c);
        caster.setDeltaMovement(Vec3.ZERO);
        Net.near(c.level, c.origin, new Net.Scene(c.id, ring.ordinal(), ring.ordinal(), caster.getId(), rank, c.origin, target));
        return c;
    }

    static boolean busy(LivingEntity e) {
        for (SkillCast c : ACTIVE) if (c.caster == e) return true;
        return false;
    }

    static void abort(LivingEntity e) {
        ACTIVE.removeIf(c -> {
            if (c.caster != e) return false;
            Net.near(c.level, c.origin, new Net.Stop(c.id));
            return true;
        });
    }

    /** Mikt op het doelwit in je vizier; anders op het punt waar je naar kijkt. */
    private static Vec3 aim(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double score = 0.93;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(RANGE), e -> harms(p, e))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double dot = to.normalize().dot(look) + (e instanceof RingGuardian ? 0.04 : 0);
            if (to.length() < RANGE && dot > score && p.hasLineOfSight(e)) {
                score = dot;
                best = e;
            }
        }
        if (best != null) return ground(p.serverLevel(), best.position().add(0, 0.5, 0), p);
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        Vec3 at = hit.getLocation();
        Vec3 flat = new Vec3(at.x - p.getX(), 0, at.z - p.getZ());
        if (hit.getType() == HitResult.Type.MISS || flat.length() < 9) {
            double yaw = Math.toRadians(p.getYRot());
            double reach = hit.getType() == HitResult.Type.MISS ? 24 : 9;
            at = new Vec3(p.getX() - Math.sin(yaw) * reach, p.getY() + 2, p.getZ() + Math.cos(yaw) * reach);
        }
        return ground(p.serverLevel(), at.add(0, 0.5, 0), p);
    }

    /** Zoekt de grond onder (of net boven) een punt. */
    static Vec3 ground(ServerLevel level, Vec3 at, LivingEntity who) {
        BlockPos pos = BlockPos.containing(at);
        for (int i = 0; i < 24 && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty(); i++) pos = pos.above();
        Vec3 top = new Vec3(at.x, pos.getY() + 0.9, at.z);
        BlockHitResult down = level.clip(new ClipContext(top, top.add(0, -40, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, who));
        return down.getType() == HitResult.Type.MISS ? new Vec3(at.x, who.getY(), at.z) : down.getLocation();
    }

    /** Wie mag door deze aanvaller geraakt worden. */
    static boolean harms(LivingEntity by, LivingEntity e) {
        if (e == by || !e.isAlive() || e.isSpectator()) return false;
        if (by instanceof RingGuardian) return e instanceof Player p ? !p.isCreative() : e instanceof OwnableEntity o && o.getOwner() instanceof Player;
        if (e instanceof AbstractVillager || e.isAlliedTo(by)) return false;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return false;
        return !(e instanceof Player p) || by instanceof Player b && b.canHarmPlayer(p);
    }

    private List<LivingEntity> victims(double radius) {
        boolean lane = caster instanceof Player && (ring == RingType.TIDE || ring == RingType.SUN);
        AABB box = new AABB(target, target).inflate(radius, radius + 6, radius);
        if (lane) box = box.minmax(new AABB(origin, origin).inflate(5));
        Vec3 path = target.subtract(origin);
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (!harms(caster, e)) return false;
            Vec3 d = e.position().subtract(target);
            if (d.x * d.x + d.z * d.z < radius * radius) return true;
            if (!lane) return false;
            double s = Math.max(0, Math.min(1, e.position().subtract(origin).dot(path) / Math.max(1, path.lengthSqr())));
            return e.position().distanceTo(origin.add(path.scale(s))) < 5;
        });
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        for (SkillCast c : List.copyOf(ACTIVE)) {
            if (!ACTIVE.contains(c)) continue;
            if (!c.caster.isAlive() || c.caster.isRemoved() || c.caster.level() != c.level) {
                abort(c.caster);
            } else if (++c.age > c.ring.duration) {
                ACTIVE.remove(c);
                c.finish();
            } else {
                c.advance();
            }
        }
        Hazards.tick();
    }

    /** Na de film: ervaring voor de ring en, na een gewone skill, de kans op een combo. */
    private void finish() {
        if (!(caster instanceof ServerPlayer p)) return;
        if (ring.fused()) {
            int xp = hit ? Levels.FUSION : Levels.CAST;
            Progress.gain(p, ring.left, xp);
            Progress.gain(p, ring.right, xp);
        } else {
            Progress.gain(p, ring, hit ? Levels.HIT : Levels.CAST);
            Progress.openCombo(p, ring);
        }
    }

    private void advance() {
        int last = ring.impacts[ring.impacts.length - 1];
        caster.setDeltaMovement(0, Math.min(0, caster.getDeltaMovement().y), 0);
        caster.fallDistance = 0;
        boolean player = caster instanceof Player;

        // Doelwitten van een speler staan in de ban van de ringen tot de laatste klap valt.
        if (player && age > 8 && age <= last) {
            boolean pull = ring == RingType.WIND || ring == RingType.VOID || ring == RingType.FIRESTORM || ring == RingType.ENDTIME;
            double reach = ring == RingType.ETERNITY || ring == RingType.ENDTIME ? 36 : ring.radius * 1.5;
            for (LivingEntity v : victims(reach)) {
                hold(v);
                double rise = !pull || age < 50 ? 0 : ring == RingType.WIND || ring == RingType.FIRESTORM ? 0.16 : 0.10;
                if (pull) {
                    Vec3 in = target.add(0, 3, 0).subtract(v.position());
                    double f = Math.min(1, in.horizontalDistance() / 4) * 0.35;
                    v.setDeltaMovement(in.normalize().x * f, v.getY() > target.y + 7 ? 0 : rise, in.normalize().z * f);
                    v.hurtMarked = true;
                } else if (!(v instanceof Player)) {
                    v.setDeltaMovement(0, Math.min(0, v.getDeltaMovement().y), 0);
                }
            }
        } else if (!player && (ring == RingType.VOID || ring == RingType.ENDTIME) && age > 40 && age < last) {
            for (LivingEntity v : victims(ring.radius * 1.6)) {
                Vec3 in = target.subtract(v.position());
                v.push(in.normalize().x * 0.045, 0, in.normalize().z * 0.045);
                v.hurtMarked = true;
            }
        }
        // De Eerste Drager laat alle tien de ringen na elkaar los.
        if (ring == RingType.FIRST && caster instanceof RingGuardian g && g.getTarget() != null && age >= 48 && (age - 48) % 14 == 0 && (age - 48) / 14 < 10) {
            Hazards.pattern(g, g.getTarget(), RingType.ALL[(age - 48) / 14], false);
        }
        while (impact < ring.impacts.length && ring.impacts[impact] <= age) strike(impact++);
    }

    private static void hold(LivingEntity v) {
        if (v instanceof RingGuardian g) g.hold(4);
        else v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6, 9, false, false));
        if (v instanceof Mob m && !(v instanceof RingGuardian)) m.getNavigation().stop();
    }

    private void strike(int n) {
        boolean last = n == ring.impacts.length - 1;
        boolean player = caster instanceof Player;
        float total = player ? ring.skillDamage * power * Config.SKILL_DAMAGE.get().floatValue() : ((RingGuardian) caster).ring.damage * 2.4F * Config.BOSS_DAMAGE.get().floatValue();
        for (LivingEntity v : victims(ring.radius)) {
            v.invulnerableTime = 0;
            if (v.hurt(source(caster), total * ring.share(n))) {
                hit = true;
                afflict(ring, v, last ? 1 : 0);
                if (last && !(v instanceof RingGuardian)) {
                    Vec3 away = v.position().subtract(target).multiply(1, 0, 1).normalize();
                    v.setDeltaMovement(away.x * 0.9, 0.65, away.z * 0.9);
                    v.hurtMarked = true;
                }
            }
        }
    }

    static DamageSource source(LivingEntity by) {
        return by.level().damageSources().indirectMagic(by, by);
    }

    /** Het elementeffect van een ring. */
    static void afflict(RingType ring, LivingEntity v, int power) {
        if (ring.fused()) {
            afflict(ring.left, v, power);
            afflict(ring.right, v, power);
            return;
        }
        switch (ring) {
            case STORM -> v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, power));
            case FLAME -> v.setSecondsOnFire(4 + 3 * power);
            case TIDE -> v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1 + power));
            case FROST -> {
                v.setTicksFrozen(Math.max(v.getTicksFrozen(), 200));
                v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2));
            }
            case STONE -> v.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 80, 1));
            case WIND -> v.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 12 + 10 * power, 2));
            case SUN -> {
                v.setSecondsOnFire(3);
                v.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100));
            }
            case SHADOW -> v.addEffect(new MobEffectInstance(v instanceof Player ? MobEffects.DARKNESS : MobEffects.BLINDNESS, 60));
            case VOID -> v.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, power));
            case ETERNITY -> v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3));
            default -> v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, power));
        }
    }

    /** Tijdens je eigen skill kun je niet geraakt worden: je ziet immers de film. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void protect(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && (busy(p) || Ascended.transforming(p))) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        ACTIVE.clear();
        Hazards.clear();
    }
}
