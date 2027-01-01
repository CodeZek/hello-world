package nl.ascension;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Hoeveel ringen een speler heeft opgenomen. Blijft bewaard na de dood. */
@Mod.EventBusSubscriber(modid = Ascension.ID)
public final class Progress {
    private static final String KEY = "tenrings_ascension:rings";
    private static final Map<UUID, long[]> COOLDOWNS = new HashMap<>();

    private Progress() {}

    public static int get(Player p) {
        return Math.min(10, p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(KEY));
    }

    public static void set(ServerPlayer p, int count) {
        CompoundTag root = p.getPersistentData();
        CompoundTag kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt(KEY, Math.max(0, Math.min(10, count)));
        root.put(Player.PERSISTED_NBT_TAG, kept);
        Net.toTracking(p, new Net.Rings(p.getId(), get(p)));
    }

    /** Resterende cooldown in ticks. */
    static int cooldown(ServerPlayer p, RingType ring) {
        long[] until = COOLDOWNS.get(p.getUUID());
        return until == null ? 0 : (int) Math.max(0, until[ring.ordinal()] - p.server.getTickCount());
    }

    static void startCooldown(ServerPlayer p, RingType ring) {
        int ticks = ring.duration + (int) (ring.cooldown * 20 * Config.COOLDOWN.get());
        COOLDOWNS.computeIfAbsent(p.getUUID(), k -> new long[10])[ring.ordinal()] = p.server.getTickCount() + ticks;
        Net.to(p, new Net.Cooldown(ring.ordinal(), ticks));
    }

    static void resetCooldowns(ServerPlayer p) {
        COOLDOWNS.remove(p.getUUID());
        for (RingType ring : RingType.ALL) Net.to(p, new Net.Cooldown(ring.ordinal(), 0));
    }

    private static void sync(Player who) {
        if (!(who instanceof ServerPlayer p)) return;
        Net.to(p, new Net.Rings(p.getId(), get(p)));
        for (RingType ring : RingType.ALL) Net.to(p, new Net.Cooldown(ring.ordinal(), cooldown(p, ring)));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        sync(e.getEntity());
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        sync(e.getEntity());
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        sync(e.getEntity());
    }

    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof Player other && e.getEntity() instanceof ServerPlayer p) {
            Net.to(p, new Net.Rings(other.getId(), get(other)));
        }
    }

    @SubscribeEvent
    public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent e) {
        COOLDOWNS.clear();
    }
}
