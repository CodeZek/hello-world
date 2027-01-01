package nl.ascension;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Eén klasse voor alle tien de bewakers; de ring bepaalt uiterlijk, kracht en aanvalspatroon. */
public final class RingGuardian extends Monster {
    public enum Action {
        NONE(0), INTRO(64), SLASH(30), SLAM(38), THROW(34), DASH(28), PATTERN(46), ULTIMATE(0), STAGGER(50);

        public final int length;

        Action(int length) {
            this.length = length;
        }
    }

    /** Volgnummer * 16 + actie, zodat ook twee gelijke aanvallen achter elkaar zichtbaar zijn voor de client. */
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(RingGuardian.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ENRAGED = SynchedEntityData.defineId(RingGuardian.class, EntityDataSerializers.BOOLEAN);
    public static final int DEATH_TICKS = 90;

    public final RingType ring;
    private final ServerBossEvent bar;
    private Action action = Action.NONE;
    public int actionAge;
    private int seen = -1;
    private int serial, rest = 30, ultimate = 200, held, lonely;
    private Vec3 dash = Vec3.ZERO;

    public RingGuardian(EntityType<? extends Monster> type, Level level, RingType ring) {
        super(type, level);
        this.ring = ring;
        this.xpReward = 60 + 40 * ring.ordinal();
        this.bar = new ServerBossEvent(getDisplayName(), ring.bar, BossEvent.BossBarOverlay.NOTCHED_10);
        setMaxUpStep(1.6F);
        setPersistenceRequired();
        if (!level.isClientSide) {
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.min(1024, ring.health * Config.BOSS_HEALTH.get()));
            setHealth(getMaxHealth());
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ACTION, 0);
        entityData.define(ENRAGED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, RingGuardian.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public Action action() {
        return Action.values()[entityData.get(ACTION) & 15];
    }

    public boolean enraged() {
        return entityData.get(ENRAGED);
    }

    public void begin(Action next) {
        action = next;
        actionAge = 0;
        entityData.set(ACTION, ++serial << 4 | next.ordinal());
        getNavigation().stop();
    }

    void hold(int ticks) {
        held = Math.max(held, ticks);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            int now = entityData.get(ACTION);
            if (now != seen) {
                seen = now;
                actionAge = 0;
            } else {
                actionAge++;
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        bar.setProgress(getHealth() / getMaxHealth());
        if (held > 0) {
            held--;
            getNavigation().stop();
            return;
        }
        LivingEntity prey = getTarget();
        if (level().getNearestPlayer(getX(), getY(), getZ(), 72, e -> e.isAlive() && !e.isSpectator()) == null) {
            if (++lonely > 1200) {
                discard();
                return;
            }
        } else {
            lonely = 0;
        }
        if (action != Action.NONE) {
            actionAge++;
            perform(prey);
            int length = action == Action.ULTIMATE ? ring.duration : action.length;
            if (actionAge >= length) {
                begin(Action.NONE);
                rest = enraged() ? 10 + random.nextInt(12) : 22 + random.nextInt(18);
            }
            return;
        }
        ultimate--;
        if (prey == null || !prey.isAlive()) return;
        getLookControl().setLookAt(prey, 30, 30);
        double range = distanceTo(prey);
        double reach = 3.2 * ring.scale;
        if (range > reach * 0.8) getNavigation().moveTo(prey, enraged() ? 1.3 : 1.1);
        else getNavigation().stop();
        if (--rest > 0) return;
        if (ultimate <= 0 && enraged()) {
            ultimate = 420 + random.nextInt(120);
            begin(Action.ULTIMATE);
            SkillCast.start(this, ring, SkillCast.ground((ServerLevel) level(), prey.position().add(0, 0.5, 0), this));
        } else if (range < reach) {
            begin(random.nextInt(5) < 3 ? Action.SLASH : random.nextBoolean() ? Action.SLAM : Action.PATTERN);
        } else if (range < 34) {
            int pick = random.nextInt(10);
            begin(pick < 3 ? Action.DASH : pick < 6 ? Action.THROW : Action.PATTERN);
        } else {
            rest = 10;
        }
    }

    private void face(LivingEntity prey, float speed) {
        if (prey == null) return;
        double dx = prey.getX() - getX(), dz = prey.getZ() - getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(), yaw, speed));
        yBodyRot = yHeadRot = getYRot();
        getLookControl().setLookAt(prey, 30, 30);
    }

    private void perform(LivingEntity prey) {
        ServerLevel level = (ServerLevel) level();
        float power = Config.BOSS_DAMAGE.get().floatValue() * ring.damage;
        switch (action) {
            case INTRO -> {
                if (actionAge == 44) {
                    announce(level);
                    sweep(5 * ring.scale, 360, power * 0.5F, 1.1);
                }
            }
            case SLASH -> {
                if (actionAge < 10 || actionAge > 14 && actionAge < 20) face(prey, 25);
                if (actionAge == 9 || actionAge == 19) {
                    Vec3 f = Vec3.directionFromRotation(0, getYRot());
                    setDeltaMovement(f.x * 0.55, 0, f.z * 0.55);
                    playSound(Ascension.SLASH.get(), 1.2F, 0.9F + random.nextFloat() * 0.3F);
                }
                if (actionAge == 11 || actionAge == 21) sweep(3.6 * ring.scale, 140, power, 0.5);
            }
            case SLAM -> {
                if (actionAge < 14) face(prey, 12);
                if (actionAge == 19) {
                    playSound(Ascension.IMPACT.get(), 1.1F, 1.25F);
                    sweep(4.2 * ring.scale, 360, power * 1.35F, 0.9);
                    Vec3 f = position().add(Vec3.directionFromRotation(0, getYRot()).scale(2 * ring.scale));
                    Net.near(level, f, new Net.Zones(ring.ordinal(), List.of(new Net.Zone(f, 3.4F * ring.scale, 0))));
                }
            }
            case THROW -> {
                face(prey, 30);
                int count = enraged() ? 3 : 1;
                for (int i = 0; i < count; i++) {
                    if (actionAge == 13 + i * 5 && prey != null) {
                        RingProjectile r = new RingProjectile(level, this, ring, prey, power * 0.9F);
                        level.addFreshEntity(r);
                        playSound(Ascension.WHIRL.get(), 1.4F, 1 + i * 0.1F);
                    }
                }
            }
            case DASH -> {
                if (actionAge < 9) face(prey, 40);
                if (actionAge == 9) {
                    dash = prey == null ? Vec3.directionFromRotation(0, getYRot()) : prey.position().subtract(position()).multiply(1, 0, 1).normalize();
                    playSound(Ascension.WHIRL.get(), 1.4F, 0.7F);
                }
                if (actionAge >= 9 && actionAge < 17) {
                    setDeltaMovement(dash.x * 1.35, getDeltaMovement().y, dash.z * 1.35);
                    sweep(2 * ring.scale, 360, power * 1.1F, 0.8);
                } else if (actionAge == 17) {
                    setDeltaMovement(Vec3.ZERO);
                }
            }
            case PATTERN -> {
                face(prey, 15);
                if (actionAge == 14 && prey != null) {
                    playSound(Ascension.CHIME.get(), 1.6F, 0.8F);
                    Hazards.pattern(this, prey, ring, enraged());
                }
            }
            case STAGGER -> {
                if (actionAge == 30) {
                    playSound(Ascension.IMPACT.get(), 1.5F, 0.8F);
                    sweep(7 * ring.scale, 360, power * 0.4F, 1.5);
                    Net.near(level, position(), new Net.Zones(ring.ordinal(), List.of(new Net.Zone(position(), 7 * ring.scale, 0))));
                }
            }
            default -> { }
        }
    }

    /** Raakt alles binnen een boog voor de bewaker. */
    private void sweep(double radius, double arc, float damage, double push) {
        Vec3 f = Vec3.directionFromRotation(0, getYRot());
        for (LivingEntity v : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius, 1.5, radius), e -> SkillCast.harms(this, e))) {
            Vec3 d = v.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > radius + v.getBbWidth() / 2 || d.length() > 1 && d.normalize().dot(f) < Math.cos(Math.toRadians(arc / 2))) continue;
            if (v.hurt(damageSources().mobAttack(this), damage)) {
                SkillCast.afflict(ring, v, 0);
                v.push(d.normalize().x * push, 0.25, d.normalize().z * push);
                v.hurtMarked = true;
            }
        }
    }

    private void announce(ServerLevel level) {
        Component name = Component.translatable("ascension.name." + ring.id()).withStyle(s -> s.withColor(ring.colorA).withBold(true));
        Component line = Component.translatable("ascension.title." + ring.id()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(this) > 64 * 64) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 15));
            p.connection.send(new ClientboundSetSubtitleTextPacket(line));
            p.connection.send(new ClientboundSetTitleTextPacket(name));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (level().isClientSide || action == Action.INTRO || isDeadOrDying()) return false;
        if (source.getEntity() instanceof RingGuardian) return false;
        boolean hit = super.hurt(source, Math.min(amount, (float) (getMaxHealth() * Config.BOSS_HIT_CAP.get())));
        if (hit && !enraged() && isAlive() && getHealth() < getMaxHealth() * 0.5F) {
            entityData.set(ENRAGED, true);
            ultimate = 40;
            SkillCast.abort(this);
            begin(Action.STAGGER);
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) {
            SkillCast.abort(this);
            bar.setProgress(0);
            Net.near(level, position(), new Net.Scene(-getId(), Net.DEFEAT, ring.ordinal(), getId(), position(), position()));
        }
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        setDeltaMovement(Vec3.ZERO);
        if (!(level() instanceof ServerLevel level)) return;
        if (deathTime == 62) {
            ItemEntity drop = new ItemEntity(level, getX(), getY() + 1.2, getZ(), new ItemStack(Ascension.RINGS.get(ring.ordinal()).get()));
            drop.setUnlimitedLifetime();
            drop.setInvulnerable(true);
            drop.setDeltaMovement(0, 0.15, 0);
            level.addFreshEntity(drop);
            ExperienceOrb.award(level, position(), xpReward);
        }
        if (deathTime >= DEATH_TICKS) remove(RemovalReason.KILLED);
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        bar.addPlayer(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        bar.removePlayer(p);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Enraged", enraged());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(ENRAGED, tag.getBoolean("Enraged"));
    }

    @Override
    public boolean canBeAffected(MobEffectInstance e) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float a, float b, DamageSource s) {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) { }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource s) {
        return SoundEvents.ANVIL_LAND;
    }

    @Override
    protected float getSoundVolume() {
        return 0.35F;
    }

    @Override
    public float getVoicePitch() {
        return 1.5F + random.nextFloat() * 0.3F;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEACON_DEACTIVATE;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 160 * 160;
    }
}
