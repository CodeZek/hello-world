package nl.ascension;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Wat een speler heeft verdiend: ringen, ringervaring en de Ascended-vorm. Blijft bewaard na de dood. */
@Mod.EventBusSubscriber(modid = Ascension.ID)
public final class Progress {
    private static final String KEY = "tenrings_ascension:rings", XP = "tenrings_ascension:xp", FORM = "tenrings_ascension:form";
    /** Plaats van de Ascended-vorm tussen de cooldowns. */
    public static final int FORM_SLOT = 10;
    private static final Map<UUID, long[]> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Combo> COMBOS = new HashMap<>();

    /** De laatst gebruikte ring en tot wanneer zijn partner een combo geeft. */
    private record Combo(RingType ring, long until) {}

    private Progress() {}

    private static CompoundTag data(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static void save(ServerPlayer p, CompoundTag kept) {
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        Net.toTracking(p, status(p));
    }

    static Net.Rings status(Player p) {
        return new Net.Rings(p.getId(), get(p), xp(p), ascended(p));
    }

    public static int get(Player p) {
        return Math.min(10, data(p).getInt(KEY));
    }

    /** Zet het aantal ringen. Ringen die je niet (meer) hebt, verliezen hun ervaring. */
    public static void set(ServerPlayer p, int count) {
        CompoundTag kept = data(p);
        count = Math.max(0, Math.min(10, count));
        int[] xp = xp(p);
        Arrays.fill(xp, count, 10, 0);
        kept.putInt(KEY, count);
        kept.putIntArray(XP, xp);
        if (count < 10) {
            kept.putBoolean(FORM, false);
            Ascended.end(p, false);
        }
        save(p, kept);
    }

    // ---- ringervaring -------------------------------------------------------------------------

    public static int[] xp(Player p) {
        return Arrays.copyOf(data(p).getIntArray(XP), 10);
    }

    /** Level van een ring; een fusie is zo sterk als haar zwakste ring. */
    public static int level(Player p, RingType ring) {
        if (ring.fused()) return Math.min(level(p, ring.left), level(p, ring.right));
        return ring.ordinal() > 9 ? 1 : Levels.of(xp(p)[ring.ordinal()]);
    }

    static void gain(ServerPlayer p, RingType ring, int amount) {
        int i = ring.ordinal();
        if (i >= get(p)) return;
        int[] xp = xp(p);
        int before = Levels.of(xp[i]);
        xp[i] = Math.min(Levels.start(Levels.MAX), xp[i] + amount);
        CompoundTag kept = data(p);
        kept.putIntArray(XP, xp);
        save(p, kept);
        int now = Levels.of(xp[i]);
        if (now == before) return;
        Net.near(p.serverLevel(), p.position(), new Net.Scene(-3_000_000 - p.getId() * 16 - i, Net.LEVEL, i, p.getId(), now, p.position(), p.position()));
        Component name = Component.translatable("ascension.ring." + ring.id()).withStyle(s -> s.withColor(ring.colorA).withBold(true));
        p.sendSystemMessage(Component.translatable(now == Levels.MAX ? "ascension.level.max" : "ascension.level.up", name, now).withStyle(ChatFormatting.GRAY));
    }

    static void setLevels(ServerPlayer p, int level) {
        int[] xp = new int[10];
        Arrays.fill(xp, 0, get(p), Levels.start(level));
        CompoundTag kept = data(p);
        kept.putIntArray(XP, xp);
        save(p, kept);
    }

    // ---- Ascended-vorm ------------------------------------------------------------------------

    public static boolean ascended(Player p) {
        return data(p).getBoolean(FORM);
    }

    static void unlockForm(ServerPlayer p) {
        CompoundTag kept = data(p);
        kept.putBoolean(FORM, true);
        save(p, kept);
    }

    // ---- combo's ------------------------------------------------------------------------------

    static void openCombo(ServerPlayer p, RingType ring) {
        RingType partner = ring.partner();
        if (partner == null || get(p) <= Math.max(partner.ordinal(), ring.ordinal())) return;
        int ticks = Config.COMBO_WINDOW.get() * 20;
        COMBOS.put(p.getUUID(), new Combo(ring, p.server.getTickCount() + ticks));
        Net.to(p, new Net.Combo(ring.ordinal(), ticks));
    }

    /** De fusie die ontstaat als de speler nu deze ring gebruikt, of null. */
    static RingType combo(ServerPlayer p, RingType ring) {
        Combo c = COMBOS.get(p.getUUID());
        return c != null && c.ring.partner() == ring && c.until >= p.server.getTickCount() ? ring.fusion() : null;
    }

    static void closeCombo(ServerPlayer p) {
        if (COMBOS.remove(p.getUUID()) != null) Net.to(p, new Net.Combo(0, 0));
    }

    // ---- cooldowns ----------------------------------------------------------------------------

    /** Resterende cooldown in ticks. */
    static int cooldown(ServerPlayer p, int slot) {
        long[] until = COOLDOWNS.get(p.getUUID());
        return until == null ? 0 : (int) Math.max(0, until[slot] - p.server.getTickCount());
    }

    /** Wachttijd van een ring nadat een skill van zoveel ticks is gestart. */
    static void startCooldown(ServerPlayer p, RingType ring, int duration) {
        double wait = ring.cooldown * 20 * Config.COOLDOWN.get() * Levels.cooldown(level(p, ring)) * (Ascended.active(p) ? .5 : 1);
        startCooldown(p, ring.ordinal(), duration + (int) wait);
    }

    static void startCooldown(ServerPlayer p, int slot, int ticks) {
        COOLDOWNS.computeIfAbsent(p.getUUID(), k -> new long[11])[slot] = p.server.getTickCount() + ticks;
        Net.to(p, new Net.Cooldown(slot, ticks));
    }

    static void resetCooldowns(ServerPlayer p) {
        COOLDOWNS.remove(p.getUUID());
        for (int i = 0; i <= FORM_SLOT; i++) Net.to(p, new Net.Cooldown(i, 0));
    }

    // ---- synchronisatie -----------------------------------------------------------------------

    private static void sync(Player who) {
        if (!(who instanceof ServerPlayer p)) return;
        Net.to(p, status(p));
        Net.to(p, Ascended.status(p));
        for (int i = 0; i <= FORM_SLOT; i++) Net.to(p, new Net.Cooldown(i, cooldown(p, i)));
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
        if (e.getTarget() instanceof ServerPlayer other && e.getEntity() instanceof ServerPlayer p) {
            Net.to(p, status(other));
            Net.to(p, Ascended.status(other));
        }
    }

    @SubscribeEvent
    public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent e) {
        COOLDOWNS.clear();
        COMBOS.clear();
    }
}
