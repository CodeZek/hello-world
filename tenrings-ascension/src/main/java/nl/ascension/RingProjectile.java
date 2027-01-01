package nl.ascension;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** Een geworpen ring: stuurt licht bij en keert terug naar zijn meester. */
public final class RingProjectile extends Entity {
    private static final EntityDataAccessor<Integer> RING = SynchedEntityData.defineId(RingProjectile.class, EntityDataSerializers.INT);
    private LivingEntity owner, prey;
    private float damage;
    private boolean back;
    private final java.util.Set<Integer> hit = new java.util.HashSet<>();

    public RingProjectile(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    RingProjectile(Level level, LivingEntity owner, RingType ring, LivingEntity prey, float damage) {
        this(Ascension.PROJECTILE.get(), level);
        this.owner = owner;
        this.prey = prey;
        this.damage = damage;
        entityData.set(RING, ring.ordinal());
        setPos(owner.getX(), owner.getY(0.65), owner.getZ());
        setDeltaMovement(prey.getEyePosition().subtract(position()).normalize().scale(1.05));
    }

    public RingType ring() {
        return RingType.of(entityData.get(RING));
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(RING, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (owner == null || !owner.isAlive() || tickCount > 100) {
                discard();
                return;
            }
            if (!back && tickCount > 26) {
                back = true;
                hit.clear();
            }
            Vec3 goal = back ? owner.position().add(0, owner.getBbHeight() * 0.6, 0) : prey.getBoundingBox().getCenter();
            Vec3 to = goal.subtract(position());
            if (back && to.length() < 1.6) {
                discard();
                return;
            }
            double turn = back ? 0.25 : tickCount < 14 ? 0.07 : 0;
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.add(to.normalize().scale(1.1).subtract(v).scale(turn)));
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.5), x -> SkillCast.harms(owner, x))) {
                if (hit.add(e.getId()) && e.hurt(damageSources().mobProjectile(this, owner), damage)) SkillCast.afflict(ring(), e, 0);
            }
        }
        setPos(position().add(getDeltaMovement()));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
