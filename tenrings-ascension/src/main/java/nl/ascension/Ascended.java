package nl.ascension;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** De Ascended-vorm: tijdelijk vliegen, taaier zijn en sterkere skills. */
@Mod.EventBusSubscriber(modid = Ascension.ID)
public final class Ascended {
    /** Duur van de transformatiescène en het moment waarop de kracht loskomt. */
    public static final int SCENE = 120, BURST = 66;
    /** Skills in deze vorm doen zoveel keer de gewone schade. */
    static final float POWER = 1.5F;
    private static final float SPEED = .08F, NORMAL_SPEED = .05F;
    /** Staat in de spelerdata zolang wij het vliegrecht geven, zodat een crash het niet blijvend maakt. */
    private static final String GRANTED = "tenrings_ascension:flight";
    private static final Map<UUID, int[]> LIVE = new HashMap<>(); // {ticks sinds de start, totale duur}

    private Ascended() {}

    /** Aan vanaf het moment dat de kracht loskomt. */
    static boolean active(ServerPlayer p) {
        int[] s = LIVE.get(p.getUUID());
        return s != null && s[0] >= BURST;
    }

    static boolean transforming(ServerPlayer p) {
        int[] s = LIVE.get(p.getUUID());
        return s != null && s[0] < SCENE;
    }

    static Net.Form status(ServerPlayer p) {
        int[] s = LIVE.get(p.getUUID());
        return s == null || s[0] < BURST ? new Net.Form(p.getId(), 0, 0) : new Net.Form(p.getId(), s[1] - s[0], s[1] - BURST);
    }

    /** De toets: aan, of eerder stoppen. */
    static void toggle(ServerPlayer p) {
        if (!Progress.ascended(p)) {
            p.displayClientMessage(Component.translatable("ascension.form.locked"), true);
            return;
        }
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping() || SkillCast.busy(p) || transforming(p)) return;
        if (active(p)) {
            end(p, true);
            return;
        }
        int wait = Progress.cooldown(p, Progress.FORM_SLOT);
        if (wait > 0) {
            p.displayClientMessage(Component.translatable("ascension.cooldown", (wait + 19) / 20), true);
            return;
        }
        LIVE.put(p.getUUID(), new int[] {0, SCENE + Config.FORM_TIME.get() * 20});
        p.setDeltaMovement(Vec3.ZERO);
        Vec3 f = Vec3.directionFromRotation(0, p.getYRot());
        Net.near(p.serverLevel(), p.position(), new Net.Scene(-2_000_000 - p.getId(), Net.TRANSFORM, RingType.FIRST.ordinal(), p.getId(), 1, p.position(), p.position().add(f.scale(6))));
    }

    static void end(ServerPlayer p, boolean cooldown) {
        int[] s = LIVE.remove(p.getUUID());
        ground(p);
        if (s == null) return;
        if (s[0] < SCENE) Net.near(p.serverLevel(), p.position(), new Net.Stop(-2_000_000 - p.getId()));
        Net.toTracking(p, status(p));
        if (!p.onGround() && p.isAlive()) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0, false, false));
        if (cooldown) {
            Progress.startCooldown(p, Progress.FORM_SLOT, Config.FORM_COOLDOWN.get() * 20);
            p.displayClientMessage(Component.translatable("ascension.form.end"), true);
        }
    }

    private static void fly(ServerPlayer p) {
        Abilities a = p.getAbilities();
        if (a.mayfly) return;
        a.mayfly = true;
        a.setFlyingSpeed(SPEED);
        p.getPersistentData().putBoolean(GRANTED, true);
        p.onUpdateAbilities();
    }

    /** Neemt alleen het vliegrecht terug dat deze mod zelf heeft gegeven. */
    private static void ground(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        if (!data.getBoolean(GRANTED)) return;
        data.remove(GRANTED);
        Abilities a = p.getAbilities();
        a.setFlyingSpeed(NORMAL_SPEED);
        if (!p.isCreative() && !p.isSpectator()) a.mayfly = a.flying = false;
        p.onUpdateAbilities();
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        int[] s = LIVE.get(p.getUUID());
        if (s == null) return;
        int t = ++s[0];
        if (t < SCENE) {
            p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
            p.fallDistance = 0;
        }
        if (t == BURST) {
            p.setHealth(p.getMaxHealth());
            Net.toTracking(p, status(p));
        }
        if (t == SCENE) {
            fly(p);
            p.getAbilities().flying = true;
            p.setDeltaMovement(0, 0.45, 0); // los van de grond, anders landt hij meteen weer
            p.hurtMarked = true;
            p.onUpdateAbilities();
        }
        if (t > SCENE && t % 20 == 0) fly(p); // ook na een wissel van spelmodus
        if (t >= BURST && t % 40 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
        }
        if (t >= s[1] && !SkillCast.busy(p)) end(p, true);
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && LIVE.containsKey(p.getUUID())) end(p, true);
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && LIVE.containsKey(p.getUUID())) end(p, true);
    }

    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) ground(p);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        LIVE.clear();
    }
}
