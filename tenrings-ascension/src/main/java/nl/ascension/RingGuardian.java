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

/**
 * Eén klasse voor alle bewakers; de ring bepaalt uiterlijk, kracht en aanvalspatroon.
 * De Eerste Drager wisselt bij elke aanval van element en staat twee keer weer op.
 */
public final class RingGuardian extends Monster {
    public enum Action {
        NONE(0), INTRO(64), SLASH(30), SLAM(38), THROW(34), DASH(28), PATTERN(46), ULTIMATE(0), STAGGER(50), BLINK(30), PHASE(100);

        public final int length;

        Action(int length) {
            this.length = length;
        }
    }

    /** Volgnummer * 16 + actie, zodat ook twee gelijke aanvallen achter elkaar zichtbaar zijn voor de client. */
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(RingGuardian.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ENRAGED = SynchedEntityData.defineId(RingGuardian.class, EntityDataSerializers.BOOLEAN);
    /** Alleen de Eerste Drager: het element van de huidige aanval en zijn fase (1 tot en met 3). */
    private static final EntityDataAccessor<Integer> ELEMENT = SynchedEntityData.defineId(RingGuardian.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(RingGuardian.class, EntityDataSerializers.INT);
    public static final int DEATH_TICKS = 90, PHASES = 3;

    public final RingType ring;
    private final ServerBossEvent bar;
    private Action action = Action.NONE;
    public int actionAge;
    private int seen = -1;
    private int serial, rest = 30, ultimate = 200, held, lonely;
    private Vec3 dash = Vec3.ZERO;
    private RingType casting;
    private int casts;
    private boolean fallen;

    public RingGuardian(EntityType<? extends Monster> type, Level level, RingType ring) {
        super(type, level);
        this.ring = ring;
        this.xpReward = 60 + 40 * ring.boss() * (ring == RingType.FIRST ? 3 : 1);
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
        entityData.define(ELEMENT, 0);
        entityData.define(STAGE, 1);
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

    public boolean first() {
        return ring == RingType.FIRST;
    }

    /** De ring waarmee deze bewaker nu vecht. */
    public RingType element() {
        return first() ? RingType.of(entityData.get(ELEMENT)) : ring;
    }

    public int phase() {
        return entityData.get(STAGE);
    }

    /** Alleen voor tests en opslag. */
    public void setPhase(int phase) {
        entityData.set(STAGE, phase);
        if (phase > 1) entityData.set(ENRAGED, true);
        bar.setColor(phase == 1 ? ring.bar : phase == 2 ? BossEvent.BossBarColor.PURPLE : BossEvent.BossBarColor.RED);
    }

    public void begin(Action next) {
        if (first() && next != Action.NONE && !level().isClientSide) entityData.set(ELEMENT, (entityData.get(ELEMENT) + 1 + random.nextInt(4)) % 10);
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
        if (held > 0 && action != Action.PHASE) {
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
            int length = action == Action.ULTIMATE && casting != null ? casting.duration : action.length;
            if (actionAge >= length) {
                begin(Action.NONE);
                rest = enraged() ? 10 + random.nextInt(12) : 22 + random.nextInt(18);
                if (first()) rest = Math.max(4, rest - 4 * phase());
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
        if (ultimate <= 0 && (enraged() || first())) {
            ultimate = first() ? 340 - 50 * phase() : 420 + random.nextInt(120);
            begin(Action.ULTIMATE);
            casting = pickUltimate();
            SkillCast.start(this, casting, SkillCast.ground((ServerLevel) level(), prey.position().add(0, 0.5, 0), this), 1, 1);
        } else if (first() && random.nextInt(6) < phase() - 1) {
            begin(Action.BLINK);
        } else if (range < reach) {
            begin(random.nextInt(5) < 3 ? Action.SLASH : random.nextBoolean() ? Action.SLAM : Action.PATTERN);
        } else if (range < 34) {
            int pick = random.nextInt(10);
            begin(pick < 3 ? Action.DASH : pick < 6 ? Action.THROW : Action.PATTERN);
        } else {
            rest = 10;
        }
    }

    /** Fase 1 losse skills, fase 2 fusies, fase 3 ook het oordeel met alle tien de ringen. */
    private RingType pickUltimate() {
        if (!first()) return ring;
        int n = casts++;
        if (phase() == 1) return element();
        if (phase() == 3 && n % 3 == 0) return RingType.FIRST;
        return element().fusion();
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
                    Net.near(level, f, new Net.Zones(element().ordinal(), List.of(new Net.Zone(f, 3.4F * ring.scale, 0))));
                }
            }
            case THROW -> {
                face(prey, 30);
                int count = first() ? 2 + 2 * phase() : enraged() ? 3 : 1;
                for (int i = 0; i < count; i++) {
                    if (actionAge == 13 + i * (first() ? 3 : 5) && prey != null) {
                        RingType thrown = first() ? RingType.of((element().ordinal() + i) % 10) : ring;
                        RingProjectile r = new RingProjectile(level, this, thrown, prey, power * (first() ? 0.55F : 0.9F));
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
                    Hazards.pattern(this, prey, element(), enraged());
                }
                if (first() && phase() > 1 && actionAge == 34 && prey != null) Hazards.pattern(this, prey, RingType.of((element().ordinal() + 5) % 10), phase() > 2);
            }
            case BLINK -> { // verdwijnt en duikt achter je op
                if (actionAge == 8 && prey != null) {
                    Vec3 behind = prey.position().subtract(Vec3.directionFromRotation(0, prey.getYRot()).scale(3.2));
                    Vec3 to = SkillCast.ground(level, behind.add(0, 0.5, 0), this);
                    if (Math.abs(to.y - prey.getY()) < 6 && level.noCollision(this, getBoundingBox().move(to.subtract(position())))) teleportTo(to.x, to.y, to.z);
                    playSound(SoundEvents.ENDERMAN_TELEPORT, 1.5F, 0.6F);
                }
                if (actionAge >= 8 && actionAge < 16) face(prey, 60);
                if (actionAge == 18) {
                    playSound(Ascension.SLASH.get(), 1.6F, 0.8F);
                    sweep(3.8 * ring.scale, 200, power * 1.1F, 0.9);
                }
            }
            case PHASE -> {
                if (actionAge < 60) setHealth(getMaxHealth() * Math.max(0.01F, actionAge / 60F));
                if (actionAge == 60) {
                    setHealth(getMaxHealth());
                    setPhase(phase() + 1);
                    ultimate = 60;
                    casts = 0;
                    sweep(9 * ring.scale, 360, power * 0.5F, 2);
                    title(level, Component.translatable("ascension.phase." + phase()).withStyle(s -> s.withColor(ring.colorA).withBold(true)),
                        Component.translatable("ascension.phase." + phase() + ".line").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                }
            }
            case STAGGER -> {
                if (actionAge == 30) {
                    playSound(Ascension.IMPACT.get(), 1.5F, 0.8F);
                    sweep(7 * ring.scale, 360, power * 0.4F, 1.5);
                    Net.near(level, position(), new Net.Zones(element().ordinal(), List.of(new Net.Zone(position(), 7 * ring.scale, 0))));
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
                SkillCast.afflict(element(), v, 0);
                v.push(d.normalize().x * push, 0.25, d.normalize().z * push);
                v.hurtMarked = true;
            }
        }
    }

    private void announce(ServerLevel level) {
        Component name = Component.translatable("ascension.name." + ring.id()).withStyle(s -> s.withColor(ring.colorA).withBold(true));
        Component line = Component.translatable("ascension.title." + ring.id()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        title(level, name, line);
    }

    private void title(ServerLevel level, Component name, Component line) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(this) > 64 * 64) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 15));
            p.connection.send(new ClientboundSetSubtitleTextPacket(line));
            p.connection.send(new ClientboundSetTitleTextPacket(name));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            entityData.set(STAGE, PHASES); // /kill en de leegte beëindigen het gevecht meteen
            return super.hurt(source, amount);
        }
        if (level().isClientSide || action == Action.INTRO || action == Action.PHASE || isDeadOrDying()) return false;
        if (source.getEntity() instanceof RingGuardian) return false;
        boolean hit = super.hurt(source, Math.min(amount, (float) (getMaxHealth() * Config.BOSS_HIT_CAP.get())));
        if (fallen) {
            fallen = false;
            SkillCast.abort(this);
            begin(Action.PHASE);
            if (level() instanceof ServerLevel level) Net.near(level, position(), new Net.Scene(-getId(), Net.PHASE, ring.ordinal(), getId(), phase() + 1, position(), position()));
        }
        if (hit && !first() && !enraged() && isAlive() && getHealth() < getMaxHealth() * 0.5F) {
            entityData.set(ENRAGED, true);
            ultimate = 40;
            SkillCast.abort(this);
            begin(Action.STAGGER);
        }
        return hit;
    }

    /** In de eerste twee fases valt de Eerste Drager wel, maar staat hij weer op. */
    @Override
    public void setHealth(float health) {
        if (health <= 0 && ring == RingType.FIRST && !level().isClientSide && phase() < PHASES) {
            fallen = true;
            health = 1;
        }
        super.setHealth(health);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) {
            SkillCast.abort(this);
            bar.setProgress(0);
            Net.near(level, position(), new Net.Scene(-getId(), Net.DEFEAT, ring.ordinal(), getId(), 1, position(), position()));
        }
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        setDeltaMovement(Vec3.ZERO);
        if (!(level() instanceof ServerLevel level)) return;
        if (deathTime == 62) {
            ItemEntity drop = new ItemEntity(level, getX(), getY() + 1.2, getZ(), new ItemStack(first() ? Ascension.HEART.get() : Ascension.RINGS.get(ring.ordinal()).get()));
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
        tag.putInt("Phase", phase());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(ENRAGED, tag.getBoolean("Enraged"));
        if (first()) setPhase(Math.max(1, Math.min(PHASES, tag.getInt("Phase"))));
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
