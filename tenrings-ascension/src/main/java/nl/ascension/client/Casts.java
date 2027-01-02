package nl.ascension.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import nl.ascension.Ascended;
import nl.ascension.Ascension;
import nl.ascension.Config;
import nl.ascension.HeartItem;
import nl.ascension.Net;
import nl.ascension.RingItem;
import nl.ascension.RingProjectile;
import nl.ascension.RingType;
import org.joml.Matrix4f;

/** Clientstaat: lopende scènes, gevarenzones, ringen per speler en cooldowns. */
@Mod.EventBusSubscriber(modid = Ascension.ID, value = Dist.CLIENT)
public final class Casts {
    static final int ABSORB_LENGTH = 72, PHASE_LENGTH = 106, LEVEL_LENGTH = 44;

    static final class Active {
        final Net.Scene msg;
        final Vec3 forward;
        final int length;
        final boolean own;
        int age;

        Active(Net.Scene msg, boolean own) {
            this.msg = msg;
            this.own = own;
            Vec3 d = msg.target().subtract(msg.origin()).multiply(1, 0, 1);
            Entity e = Fx.mc().level == null ? null : Fx.mc().level.getEntity(msg.caster());
            this.forward = d.length() > .5 ? d.normalize() : Vec3.directionFromRotation(0, e == null ? 0 : e.getYRot()).normalize();
            this.length = switch (msg.scene()) {
                case Net.ABSORB -> ABSORB_LENGTH;
                case Net.DESCEND -> 90;
                case Net.DEFEAT -> 94;
                case Net.TRANSFORM -> Ascended.SCENE;
                case Net.PHASE -> PHASE_LENGTH;
                case Net.LEVEL -> LEVEL_LENGTH;
                default -> RingType.of(msg.scene()).duration;
            };
        }

        /** Ringskill, fusie of het oordeel van de Eerste Drager. */
        boolean skill() { return msg.scene() < Net.ABSORB; }
        /** Scènes waarin de uitvoerder een houding aanneemt en de filmcamera meekijkt. */
        boolean film() { return skill() || msg.scene() == Net.ABSORB || msg.scene() == Net.TRANSFORM; }
        boolean still() { return skill() || msg.scene() == Net.TRANSFORM; }
        float yaw() { return (float) Math.toDegrees(Math.atan2(forward.z, forward.x)) - 90; }
    }

    private static final class Spot {
        final int ring;
        final Net.Zone zone;
        int age;

        Spot(int ring, Net.Zone zone) {
            this.ring = ring;
            this.zone = zone;
        }
    }

    static final Fx FX = new Fx();
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final List<Spot> SPOTS = new ArrayList<>();
    private static final Map<Integer, Integer> RINGS = new HashMap<>();
    /** Resterende tijd van de Ascended-vorm per speler: {nu, totaal}. */
    private static final Map<Integer, int[]> FORMS = new HashMap<>();
    /** Tien ringen en daarachter de Ascended-vorm. */
    static final int[] COOLDOWN = new int[11], COOLDOWN_MAX = new int[11];
    static int[] xp = new int[10];
    static boolean ascended;
    /** De laatst gebruikte ring, en hoe lang zijn partner nog een combo geeft. */
    static int comboRing, comboTicks, comboMax;
    private static ClientLevel world;
    private static boolean captured;
    /** Alleen voor ontwikkeling: zet alle scènes vast op dit tijdstip. */
    public static float frozen = -1;

    private Casts() {}

    /** Alleen voor ontwikkeling: shaders opnieuw laden. */
    public static void reload() {
        FX.reload();
    }

    // ---- netwerk ------------------------------------------------------------------------------

    public static void receive(Object msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (msg instanceof Net.Rings r) {
            RINGS.put(r.entity(), r.count());
            if (r.entity() == mc.player.getId()) {
                xp = r.xp();
                ascended = r.form();
                Hud.ringsChanged(r.count());
            }
        } else if (msg instanceof Net.Combo c) {
            comboRing = c.ring();
            comboTicks = comboMax = c.ticks();
        } else if (msg instanceof Net.Form f) {
            if (f.ticks() > 0) FORMS.put(f.entity(), new int[] {f.ticks(), f.total()});
            else FORMS.remove(f.entity());
        } else if (msg instanceof Net.Cooldown c) {
            COOLDOWN[c.ring()] = COOLDOWN_MAX[c.ring()] = c.ticks();
        } else if (msg instanceof Net.Scene s) {
            ACTIVE.removeIf(a -> a.msg.id() == s.id());
            ACTIVE.add(new Active(s, s.caster() == mc.player.getId()));
        } else if (msg instanceof Net.Stop s) {
            ACTIVE.removeIf(a -> a.msg.id() == s.id());
        } else if (msg instanceof Net.Zones z) {
            for (Net.Zone zone : z.zones()) SPOTS.add(new Spot(z.ring(), zone));
        }
    }

    static int rings(Entity e) {
        return RINGS.getOrDefault(e.getId(), 0);
    }

    static Active of(Entity e) {
        for (Active a : ACTIVE) if (a.msg.caster() == e.getId() && a.film()) return a;
        return null;
    }

    static Active own() {
        for (Active a : ACTIVE) if (a.own && a.film()) return a;
        return null;
    }

    /** {resterend, totaal} van de Ascended-vorm, of null. */
    static int[] form(Entity e) {
        return FORMS.get(e.getId());
    }

    /** De ring die nu een combo zou geven, of null. */
    static RingType partner() {
        return comboTicks > 0 ? RingType.of(comboRing).partner() : null;
    }

    /** De eigen scène als de filmcamera aan staat. */
    static Active cinema() {
        return Config.CINEMA.get() ? own() : null;
    }

    static float time(Active a, float partial) {
        return frozen >= 0 ? frozen : a.age + partial;
    }

    // ---- tijd ---------------------------------------------------------------------------------

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            ACTIVE.clear();
            SPOTS.clear();
            FORMS.clear();
            comboTicks = 0;
            if (world == null) RINGS.clear();
        }
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        for (int i = 0; i < COOLDOWN.length; i++) if (COOLDOWN[i] > 0) COOLDOWN[i]--;
        if (comboTicks > 0) comboTicks--;
        FORMS.values().removeIf(f -> --f[0] <= 0);
        Hud.tick();
        for (Iterator<Spot> it = SPOTS.iterator(); it.hasNext();) {
            Spot s = it.next();
            if (s.age == s.zone.delay()) {
                play(SoundEvents.GENERIC_EXPLODE, s.zone.at(), .35F, 1.3F + world.random.nextFloat() * .3F);
            }
            if (++s.age > s.zone.delay() + 18) it.remove();
        }
        for (Iterator<Active> it = ACTIVE.iterator(); it.hasNext();) {
            Active a = it.next();
            if (frozen < 0) {
                Sounds.at(a);
                a.age++;
            }
            if (a.age > a.length || a.own && !mc.player.isAlive()) {
                it.remove();
                continue;
            }
            if (world.getEntity(a.msg.caster()) instanceof LivingEntity caster && a.still()) {
                caster.yBodyRot = caster.yHeadRot = a.yaw();
                caster.yBodyRotO = caster.yHeadRotO = a.yaw();
                if (a.own) {
                    caster.setYRot(a.yaw());
                    caster.yRotO = a.yaw();
                    caster.setXRot(4);
                    caster.xRotO = 4;
                }
            }
        }
    }

    static void play(SoundEvent sound, Vec3 at, float volume, float pitch) {
        Fx.mc().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.PLAYERS, volume, pitch, net.minecraft.util.RandomSource.create(), at.x, at.y, at.z));
    }

    // ---- tekenen ------------------------------------------------------------------------------

    /** Tussen AFTER_SKY en AFTER_LEVEL mogen entiteitslagen ringen toevoegen. */
    static boolean collecting() {
        return captured;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            FX.clear();
            FX.cam = e.getCamera().getPosition();
            FX.view.set(e.getPoseStack().last().pose());
            FX.proj.set(e.getProjectionMatrix());
            FX.vp.set(FX.proj).mul(FX.view);
            FX.time = frozen >= 0 ? frozen + 400 : (mc.level.getGameTime() % 24000) + e.getPartialTick();
            float sun = mc.level.getSkyDarken(e.getPartialTick());
            FX.day = Mth.clamp(sun, .12F, 1) * (mc.level.dimensionType().hasSkyLight() ? 1 : .6F);
            captured = true;
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && captured) {
            captured = false;
            compose(mc, e.getPartialTick());
            FX.render(mc.getMainRenderTarget());
        }
    }

    private static void compose(Minecraft mc, float partial) {
        boolean film = cinema() != null;
        for (Active a : List.copyOf(ACTIVE)) {
            Entity caster = mc.level.getEntity(a.msg.caster());
            Vec3 at = caster != null && (a.still() || a.msg.scene() >= Net.PHASE) ? caster.getPosition(partial) : a.msg.origin();
            double tall = caster == null ? 1.8 : caster.getBbHeight();
            if (a.still()) at = at.add(0, Poses.lift(a, time(a, partial)), 0);
            Stage.play(FX, a, time(a, partial), at, tall, a.own);
            if (a.own && film && a.film()) {
                float t = time(a, partial);
                FX.bars = (float) (.105 * Stage.s(0, 10, t) * (1 - Stage.s(a.length - 10, a.length - 1, t)));
                FX.vignette = Math.max(FX.vignette, .22F);
            }
        }
        for (Spot s : SPOTS) {
            RingType r = RingType.of(s.ring);
            float t = s.age + partial, due = s.zone.delay();
            Vec3 at = s.zone.at();
            double rad = s.zone.radius();
            if (t < due) {
                FX.zone(at, rad, r.colorA, t / due, .9);
            } else {
                double k = (t - due) / 18, f = 1 - Stage.s(.35, 1, k);
                erupt(r, at, rad, k, f, s.hashCode());
            }
        }
        for (AbstractClientPlayer p : mc.level.players()) {
            int[] form = form(p);
            if (form == null || p.isInvisible() || p.isSpectator()) continue;
            Active a = of(p);
            float t = a == null ? 0 : time(a, partial);
            double show = 1;
            if (a != null && a.msg.scene() == Net.TRANSFORM) show = Stage.s(100, 118, t); // de scène tekent haar eigen vleugels
            if (a != null && a.msg.scene() == 7 && t > 22 && t < 126) show = 0;
            if (show > 0) Aura.draw(FX, p, partial, form[0] - partial, show, a == null ? 0 : Poses.lift(a, t), p == mc.player && !film && mc.options.getCameraType().isFirstPerson());
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RingProjectile p) {
                RingType r = p.ring();
                Vec3 at = p.getPosition(partial).add(0, .3, 0), v = p.getDeltaMovement();
                FX.ring(r.colorA, r.colorB, at, .95, .09, 2.6).rx(.25).ry(FX.time * .8);
                FX.glow(r.colorA, r.colorB, at, 1.9, 1).alpha(.6);
                FX.ribbon(r.colorA, r.colorB, List.of(at, at.subtract(v.scale(2)), at.subtract(v.scale(4.5))), .55, .03);
                FX.light(at, 8, r.colorA, 1.2);
            } else if (e instanceof ItemEntity i && i.getItem().getItem() instanceof RingItem ring) {
                // Een gevallen ring is van ver te zien.
                RingType r = ring.ring;
                Vec3 at = i.getPosition(partial);
                float t = e.tickCount + partial;
                FX.ring(r.colorA, r.colorB, at.add(0, .9 + Math.sin(t * .08) * .1, 0), .55, .07, 1.8).rx(Math.PI / 2 - .2).ry(t * .06);
                FX.draw(Fx.TUBE, Fx.ENERGY, r.colorA, r.colorB, at).p(1, 5, .05, 0).scale(.2, 30, .2).alpha(.35);
                FX.sparks(Fx.RISE, r.colorA, r.colorB, at, 90, .035).p(.9, 3, .012, 0).seed(e.getId());
                FX.light(at.add(0, 1, 0), 7, r.colorA, 1);
            } else if (e instanceof ItemEntity i && i.getItem().getItem() instanceof HeartItem) {
                Vec3 at = i.getPosition(partial).add(0, 1.1, 0);
                float t = e.tickCount + partial;
                for (int k = 0; k < 10; k++) {
                    RingType r = RingType.ALL[k];
                    FX.ring(r.colorA, r.colorB, at, .55 + k * .05, .03, 2).ry(k * .63 + t * .04).rx(t * .05 + k * .7);
                }
                RingType r = RingType.FIRST;
                FX.glow(r.colorA, r.colorB, at, 1.6 + .2 * Math.sin(t * .15), 2);
                FX.draw(Fx.TUBE, Fx.ENERGY, r.colorA, r.colorB, at.add(0, -1.1, 0)).p(1, 5, .05, 0).scale(.35, 40, .35).alpha(.45);
                FX.sparks(Fx.RISE, r.colorA, r.colorB, at, 200, .035).p(1.4, 3, .012, 0);
                FX.light(at, 10, r.colorA, 1.4);
            }
        }
    }

    /** Uitbarsting van een gevarenzone, per element anders. */
    private static void erupt(RingType r, Vec3 at, double rad, double k, double f, int seed) {
        double g = Stage.out(k * 3);
        int A = r.colorA, B = r.colorB;
        FX.wave(at, rad * 1.5 * g, .5, A, 1.6 * f);
        switch (r) {
            case STORM -> FX.bolt(A, B, at.add(2, 24, 1), at, .26, .12, seed, f);
            case FLAME, SUN -> {
                FX.draw(Fx.TUBE, Fx.FIRE, A, B, at).p(.5, .05, 0, 0).seed(seed % 50).scale(rad * .8, rad * 3.2 * g, rad * .8).pr(k * .8);
                FX.sparks(Fx.BURST, A, B, at, 120, .07).p(rad * 2, 4, 0, 0).pr(k).seed(seed % 97);
            }
            case FROST -> {
                for (int i = 0; i < 6; i++) {
                    double a = i * 1.05 + seed;
                    Vec3 d = new Vec3(Math.cos(a) * .45, 1, Math.sin(a) * .45);
                    FX.draw(Fx.SHARD, Fx.ICE, A, B, at.add(d.x * rad * .5, -.3, d.z * rad * .5)).seed(i).along(d).scale(rad * 1.3, rad * (1.1 + .2 * (i % 3)) * g * f, rad * 1.3);
                }
            }
            case STONE -> {
                for (int i = 0; i < 6; i++) {
                    double a = i * 1.05 + seed;
                    Vec3 d = new Vec3(Math.cos(a) * .7, 1, Math.sin(a) * .7);
                    FX.draw(Fx.SHARD, Fx.ROCK, A, B, at.add(d.x * rad * .4, -.4, d.z * rad * .4)).p(0, 1.6, 0, 0).seed(i).along(d).scale(rad * 1.6, rad * .9 * g * f, rad * 1.6);
                }
                FX.sparks(Fx.BURST, 0x8A7B6A, A, at, 160, .09).p(rad * 2, 7, 0, 0).pr(k).seed(seed % 97);
            }
            case SHADOW -> FX.draw(Fx.ARC, Fx.CUT, A, B, at.add(0, 1, 0)).pr(k * 2).ry(seed).rx(1.2).scale(rad * 1.5).alpha(1.6);
            default -> {
                FX.draw(Fx.TUBE, Fx.ENERGY, A, B, at).p(1.4, 4, .2, 0).scale(rad * .75 * f + .05, rad * 3 * g, rad * .75 * f + .05).alpha(1.2 * f);
                FX.sparks(Fx.BURST, A, B, at, 140, .06).p(rad * 2, 4, 0, 0).pr(k).seed(seed % 97);
            }
        }
        FX.light(at.add(0, 1, 0), rad * 3, A, 1.4 * f);
        FX.shake = Math.max(FX.shake, (float) (.5 * Math.exp(-k * 7) * Mth.clamp(1.1 - at.distanceTo(FX.cam) / (rad * 5 + 6), 0, 1)));
    }

    // ---- besturing en beeld -------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void move(MovementInputUpdateEvent e) {
        Active a = own();
        if (a == null || !a.still()) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        if (cinema() != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Pre e) {
        Active a = cinema();
        if (a == null) return;
        Hud.subtitle(e.getGuiGraphics(), a, time(a, e.getPartialTick()), e.getWindow().getGuiScaledWidth(), e.getWindow().getGuiScaledHeight());
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        Active a = cinema();
        if (a != null) e.setFOV(Director.view(a, time(a, (float) e.getPartialTick())).fov());
    }

    /** Camera schudt met de effecten mee (waarde van het vorige frame). */
    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        Active a = cinema();
        if (a != null) e.setRoll(Director.view(a, time(a, (float) e.getPartialTick())).roll());
        float power = FX.shake * Config.SHAKE.get().floatValue() * Fx.mc().options.screenEffectScale().get().floatValue();
        if (power < .01F || Fx.mc().isPaused()) return;
        float c = FX.time;
        e.setPitch(e.getPitch() + power * (float) (Math.sin(c * 2.9) * .6 + Math.sin(c * 4.7 + 1) * .4));
        e.setYaw(e.getYaw() + power * (float) (Math.sin(c * 2.3 + 2) * .6 + Math.sin(c * 5.1) * .4));
        e.setRoll(e.getRoll() + power * .8F * (float) Math.sin(c * 3.7 + 4));
    }

    @SubscribeEvent
    public static void player(RenderPlayerEvent.Pre e) {
        if (!(e.getEntity() instanceof AbstractClientPlayer p)) return;
        Active a = of(p);
        if (a == null) return;
        float t = time(a, e.getPartialTick());
        if (a.msg.scene() == 7 && t > 24 && t < 76) { // Duizend Sneden: de uitvoerder lost op in schaduw
            e.setCanceled(true);
            return;
        }
        Vec3 o = a.msg.scene() == 7 && t >= 76 && t < 124 ? exit(a, p.getPosition(e.getPartialTick())) : Vec3.ZERO;
        e.getPoseStack().translate(o.x, o.y + Poses.lift(a, t), o.z);
    }

    /** Waar de uitvoerder na Duizend Sneden weer opduikt: achter het doelwit. */
    private static Vec3 exit(Active a, Vec3 at) {
        return a.msg.target().add(a.forward.scale(7)).subtract(at);
    }

    static Matrix4f world(Matrix4f pose) {
        return new Matrix4f(FX.view).invert().mul(pose);
    }
}
