package vincent;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;

/** The teammate himself: a real server side player whose input comes from {@link Bot}. */
public final class Vincent extends ServerPlayer {
    public static final String NAME = "Vincent";
    public final Bot bot;

    private Vincent(MinecraftServer server, ServerLevel level, GameProfile profile) {
        super(server, level, profile);
        bot = new Bot(this);
    }

    static GameProfile profile() {
        return new GameProfile(UUIDUtil.createOfflinePlayerUUID("vincent-ai-teammate"), NAME);
    }

    static Vincent join(MinecraftServer server, ServerPlayer owner) {
        boolean known = server.playerDataStorage.getPlayerDataFolder().toPath().resolve(profile().getId() + ".dat").toFile().exists();
        Vincent v = new Vincent(server, server.overworld(), profile());
        server.getPlayerList().placeNewPlayer(new FakeConnection(), v);
        v.setGameMode(GameType.SURVIVAL);
        v.entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7f);
        if (v.getHealth() <= 0) v.setHealth(v.getMaxHealth());
        if (owner != null && (!known || v.level() != owner.level() || v.distanceTo(owner) > 64)) v.warpTo(owner);
        return v;
    }

    void warpTo(ServerPlayer owner) {
        Vec3 p = Bot.safeSpotNear(owner.serverLevel(), owner.blockPosition());
        warp(owner.serverLevel(), p == null ? owner.position() : p);
    }

    void warp(ServerLevel level, Vec3 p) {
        stopRiding();
        teleportTo(level, p.x, p.y, p.z, getYRot(), 0);
        if (isChangingDimension()) hasChangedDimension();
        connection.resetPosition();
        setDeltaMovement(Vec3.ZERO);
        fallDistance = 0;
        bot.nav.reset();
    }

    @Override public void tick() {
        if (server.getTickCount() % 10 == 0) {
            connection.resetPosition();
            serverLevel().getChunkSource().move(this);
        }
        super.tick();
        if (isAlive() && !isRemoved()) bot.tick();
        try { doTick(); } catch (RuntimeException e) { broken(e); }
    }

    private int faults, lastFault = -1000;

    /** A broken item or power of some mod must not take the player's whole game down because Vincent wears it. */
    private void broken(RuntimeException e) {
        if (tickCount - lastFault > 200) faults = 0;
        lastFault = tickCount;
        if (++faults > 5) { VincentMod.onServer(VincentMod::leave); return; }
        VincentMod.LOG.error("Something Vincent wears or holds is broken; he puts it away", e);
        Powers.reset(this);
        bot.inv.noSuit = true;
        bot.inv.undress();
        if (faults == 1) VincentMod.brain.event("One of your powers or items is bugged, so you took everything off.", 1, "Whoa, that thing is bugged. Taking it off.");
    }

    @Override public Entity changeDimension(ServerLevel level, ITeleporter teleporter) {
        Entity e = super.changeDimension(level, teleporter);
        if (isChangingDimension()) hasChangedDimension();
        return e;
    }

    @Override public void die(DamageSource source) {
        BlockPos where = blockPosition();
        var dim = level().dimension();
        super.die(source);
        bot.onDeath(source, where, dim);
    }

    /** Players normally respawn as a new object after a button press; Vincent gets back up by himself. */
    @Override protected void tickDeath() {
        if (++deathTime < 40) return;
        deathTime = 0;
        dead = false;
        setHealth(getMaxHealth());
        getFoodData().setFoodLevel(20);
        getFoodData().setSaturation(5);
        removeAllEffects();
        clearFire();
        setAirSupply(getMaxAirSupply());
        setPose(Pose.STANDING);
        ServerPlayer owner = bot.owner();
        ServerLevel level = owner != null ? owner.serverLevel() : server.overworld();
        BlockPos at = owner != null ? owner.blockPosition() : level.getSharedSpawnPos();
        Vec3 p = Bot.safeSpotNear(level, at);
        warp(level, p == null ? Vec3.atBottomCenterOf(at) : p);
        // Re-track the entity so clients drop the corpse and see a fresh player.
        serverLevel().getChunkSource().removeEntity(this);
        serverLevel().getChunkSource().addEntity(this);
        bot.onRespawn();
    }

    @Override public String getIpAddress() { return "127.0.0.1"; }
}
