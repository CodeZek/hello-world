package nl.ascension.client;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Camerashots per skill. Posities zijn (rechts, omhoog, vooruit) ten opzichte van de uitvoerder of het doelwit. */
public final class Director {
    record Frame(Vec3 eye, Vec3 look, float fov, float roll) {}

    /** van, tot, {pos-anker, r,u,f begin, r,u,f eind}, {kijk-anker, r,u,f begin, r,u,f eind}, fov begin/eind, rol begin/eind. */
    private record Shot(double from, double to, int pa, double[] p, int la, double[] l, double fov0, double fov1, double r0, double r1) {}

    private static final int C = 0, T = 1, M = 2; // M = midden tussen beide

    private static double[] v(double... d) { return d; }

    private static Shot shot(double a, double b, int pa, double[] p, int la, double[] l, double f0, double f1, double r0, double r1) {
        return new Shot(a, b, pa, p, la, l, f0, f1, r0, r1);
    }

    private static final Shot[][] SHOTS = {
        { // Hemelse Toorn
            shot(0, 34, C, v(1.5, .5, 3.4, -1.2, 1.0, 2.9), C, v(0, 1.3, 0, 0, 1.9, 0), 52, 44, -6, 3),
            shot(34, 74, C, v(-2.6, 1.0, -5.5, -3.4, 1.4, -7), T, v(0, 9, 0, 0, 21, 0), 70, 84, 3, -3),
            shot(74, 90, T, v(12, 27, -13, 10, 21, -12), T, v(0, 1, 0, 0, 4, 0), 78, 70, 10, -4),
            shot(90, 130, T, v(21, 5, -9, 23, 8, 6), T, v(0, 10, 0, 0, 8, 0), 80, 72, -3, 1),
        },
        { // Drakeninferno
            shot(0, 30, C, v(-2.6, .7, 3.2, 2.2, 1.2, 3.4), C, v(0, 1.2, 0, 0, 1.3, 0), 54, 48, 5, -3),
            shot(30, 66, C, v(12, 2.5, -9, 15, 12, -3), C, v(0, 5, 0, 0, 13, 1), 72, 78, 0, 6),
            shot(66, 89, T, v(-9, 1.6, 9, -7.5, 1.3, 8), T, v(0, 20, -4, 0, 3, 0), 84, 74, -8, 2),
            shot(89, 140, T, v(20, 7, -15, 26, 12, -10), T, v(0, 6, 0, 0, 9, 0), 78, 70, 2, -1),
        },
        { // Leviathanvloed
            shot(0, 26, C, v(2.4, 1.1, 2.9, 1.2, .8, 3.8), C, v(0, 1.3, 0, 0, 1.4, 0), 50, 52, -3, 2),
            shot(26, 58, C, v(-2.2, .7, 8.5, 1.4, .9, 11.5), C, v(0, 2.2, -4, 0, 5.5, -6), 66, 80, 3, -2),
            shot(58, 84, M, v(25, 7, -2, 23, 6, 5), M, v(0, 4, -2, 0, 5, 6), 74, 74, -3, 2),
            shot(84, 104, T, v(-7, 1.4, 14, -8, 2.2, 16), T, v(0, 5, -6, 0, 5, 0), 84, 82, 4, -2),
            shot(104, 140, T, v(-22, 9, 12, -25, 15, 4), T, v(0, 9, 0, 0, 10, 0), 76, 70, 0, 0),
        },
        { // Absoluut Nulpunt
            shot(0, 34, C, v(1.9, 1.6, 2.3, 1.3, 1.5, 2.6), C, v(0, 1.5, 0, 0, 1.4, 0), 46, 40, 2, -2),
            shot(34, 52, C, v(-3.2, .6, -2.4, -2.2, 1.4, -4.2), T, v(0, .5, -6, 0, 3, 0), 74, 82, -5, 0),
            shot(52, 97, T, v(17, 3, -13, 19, 6, 9), T, v(0, 4, 0, 0, 5, 0), 66, 56, 2, -2),
            shot(97, 101, C, v(1, 1.6, 1.7, .9, 1.6, 1.6), C, v(0, 1.55, 0, 0, 1.55, 0), 42, 36, 0, 0),
            shot(101, 130, T, v(-17, 3.5, -16, -21, 8, -18), T, v(0, 5, 0, 0, 5, 0), 84, 72, -4, 0),
        },
        { // Vuist van de Berg
            shot(0, 32, C, v(-1.7, .35, 3.1, -2.2, .5, 3.9), C, v(0, 1.3, 0, 0, 2.2, 0), 56, 62, -4, 4),
            shot(32, 70, T, v(21, 4, 19, 11, 9, 25), T, v(0, 12, 0, 0, 25, 0), 74, 62, 3, -3),
            shot(70, 84, T, v(-13, 2, 15, -12, 1.8, 14), T, v(0, 22, 0, 0, 7, 0), 88, 80, 8, 0),
            shot(84, 130, T, v(-24, 7, -17, -28, 14, -14), T, v(0, 5, 0, 0, 6, 0), 84, 70, -2, 1),
        },
        { // Drakentornado
            shot(0, 30, C, v(2.6, .8, -2.7, 2.1, 1.0, 3.0), C, v(0, 1.2, 0, 0, 1.5, 0), 58, 56, 4, -3),
            shot(30, 58, C, v(-4, 1.2, -6, -5, 2, -9), T, v(0, 4, 0, 0, 13, 0), 72, 82, -3, 3),
            shot(58, 98, T, v(-23, 8, -12, 15, 15, -20), T, v(0, 10, 0, 0, 11, 0), 74, 74, 0, 5),
            shot(98, 112, T, v(4, 44, 3, 1.5, 36, 1), T, v(0, 0, 0, 0, 0, 0), 72, 50, 0, 50),
            shot(112, 140, T, v(25, 6, -14, 31, 12, -10), T, v(0, 9, 0, 0, 8, 0), 84, 72, 3, 0),
        },
        { // Zonnelans
            shot(0, 30, C, v(1.0, 1.1, 3.8, -.9, 1.5, 3.4), C, v(0, 1.4, 0, 0, 1.6, -1), 54, 56, 0, 0),
            shot(30, 66, C, v(6.5, 2.2, 3.2, 8, 2.0, 7), C, v(0, 1.6, 2, 0, 1.6, 4.5), 62, 66, -4, 2),
            shot(66, 82, C, v(.0, 1.9, 15, .2, 1.8, 16.5), C, v(0, 1.6, 0, 0, 1.6, 0), 50, 30, 0, 3),
            shot(82, 100, C, v(-3.2, 2.9, -5, -3.8, 3.3, -6.2), T, v(0, 2, 0, 0, 2, 0), 86, 78, -5, 0),
            shot(100, 140, T, v(24, 8, -10, 26, 13, -3), T, v(0, 3, 0, 0, 5, 0), 78, 70, 2, 0),
        },
        { // Duizend Sneden
            shot(0, 24, C, v(1.7, 1.2, 2.2, 1.0, 1.6, 2.4), C, v(0, 1.3, 0, 0, 1.55, 0), 48, 36, -3, 3),
            shot(24, 48, T, v(-26, 9, -20, -19, 5, -17), T, v(0, 5, 0, 0, 4, 0), 74, 66, 2, 0),
            shot(48, 62, T, v(8, 2.5, -7, 9, 3.5, 5), T, v(0, 2, 0, 0, 2.5, 0), 84, 80, -10, 8),
            shot(62, 76, T, v(-8, 7, 6, -3, 9, 7), T, v(0, 2, 0, 0, 2, 0), 82, 78, 12, -6),
            shot(76, 100, T, v(1.9, 1.2, 10.6, 1.4, 1.3, 9.8), T, v(0, 1.7, 5, 0, 1.6, 3), 62, 48, 0, 0),
            shot(100, 130, T, v(21, 7, -17, 25, 11, -15), T, v(0, 5, 0, 0, 6, 0), 84, 72, 3, 0),
        },
        { // Singulariteit
            shot(0, 32, C, v(-2.3, .6, 2.5, 1.5, .9, 3.2), C, v(0, 1.3, 0, 0, 1.7, 0), 52, 48, -5, 4),
            shot(32, 66, C, v(3, 1.0, -6, 4.5, 1.6, -9), T, v(0, 5, 0, 0, 8, 0), 70, 76, 2, -3),
            shot(66, 108, T, v(-21, 6, -17, 20, 12, -19), T, v(0, 8, 0, 0, 8, 0), 72, 60, -3, 6),
            shot(108, 112, T, v(7, 9, -12, 6.5, 9, -11), T, v(0, 8, 0, 0, 8, 0), 40, 32, 0, 0),
            shot(112, 150, T, v(33, 11, -28, 40, 20, -31), T, v(0, 7, 0, 0, 9, 0), 80, 72, 4, 0),
        },
        { // Eeuwigheid
            shot(0, 30, C, v(.2, 1.0, 4.4, -.2, 1.4, 3.2), C, v(0, 1.5, 0, 0, 1.8, 0), 52, 42, 0, 0),
            shot(30, 62, C, v(-7, 2.2, 11, -4, 3.4, 15), C, v(0, 3, 0, 0, 4.2, 0), 64, 74, 4, 0),
            shot(62, 102, T, v(25, 3.5, -13, -7, 6, -27), T, v(0, 6, 0, 0, 7, 0), 76, 74, -3, 3),
            shot(102, 128, T, v(-15, 5, 12, -17, 8, 6), T, v(0, 2.5, 0, 0, 3, 0), 78, 72, 6, -4),
            shot(128, 146, T, v(6, 1, -11, 6.5, 1.1, -12.5), T, v(0, 22, 0, 0, 4, 0), 92, 84, -6, 0),
            shot(146, 170, T, v(-38, 13, -32, -44, 20, -34), T, v(0, 12, 0, 0, 14, 0), 84, 74, 3, 0),
        },
        { // Onweersvloed
            shot(0, 41, C, v(2.6, .9, 5.6, -2.0, 1.3, 5.2), C, v(0, 1.5, .8, 0, 1.6, 1), 62, 50, -4, 3),
            shot(41, 62, C, v(-3, 1.2, -6, -3.6, 2, -9), T, v(0, 4, 0, 0, 18, 0), 70, 84, 3, -2),
            shot(62, 82, T, v(4, 2.5, -8, 6, 3.5, -5), T, v(-4, 6, 16, -6, 8, 14), 88, 80, -3, 3),
            shot(82, 98, T, v(25, 31, -20, 17, 25, -15), T, v(0, 3, 0, 0, 4, 0), 74, 66, 6, -2),
            shot(98, 128, T, v(27, 6, -14, 28, 11, 8), T, v(0, 12, 0, 0, 16, 0), 82, 80, -2, 2),
            shot(128, 150, T, v(-19, 5, -17, -15, 3, -14), T, v(0, 29, 0, 0, 16, 0), 82, 80, 4, 0),
            shot(150, 176, T, v(34, 11, -25, 39, 17, -22), T, v(0, 9, 0, 0, 10, 0), 80, 70, 2, 0),
        },
        { // Vuurtornado
            shot(0, 39, C, v(-2.6, .8, 5.4, 1.9, 1.2, 5.2), C, v(0, 1.5, .8, 0, 1.6, 1), 62, 50, 5, -3),
            shot(39, 64, C, v(3.4, 1.1, -6, 4.4, 2, -10), T, v(0, 3, 0, 0, 16, 0), 72, 84, -3, 2),
            shot(64, 104, T, v(-29, 7, -16, 18, 13, -28), T, v(0, 12, 0, 0, 14, 0), 78, 74, 0, 4),
            shot(104, 132, T, v(17, 1.8, 15, 20, 3, 9), T, v(0, 15, 0, 0, 20, 0), 94, 88, -5, 3),
            shot(132, 148, T, v(31, 14, -20, 27, 12, -17), T, v(0, 13, 0, 0, 12, 0), 64, 48, 2, 0),
            shot(148, 182, T, v(-8, 7, 33, 5, 9, 39), T, v(0, 7, 0, 0, 20, 0), 84, 74, -3, 0),
        },
        { // Hemelgletsjer
            shot(0, 39, C, v(2.2, 1.5, 5.6, -1.8, .9, 5.0), C, v(0, 1.5, .8, 0, 1.6, 1), 62, 50, -3, 3),
            shot(39, 60, C, v(-3, 1.2, -6, -4, 2, -10), T, v(0, 3, 0, 0, 26, 0), 72, 86, 2, -3),
            shot(60, 88, T, v(-27, 9, -22, -33, 26, 4), T, v(0, 26, 0, 0, 30, 0), 78, 72, -3, 2),
            shot(88, 103, T, v(13, 1.6, 15, 14, 1.5, 16), T, v(0, 30, 0, 0, 7, 0), 94, 84, 6, 0),
            shot(103, 132, T, v(31, 8, -18, 35, 15, -5), T, v(0, 8, 0, 0, 9, 0), 84, 74, -3, 1),
            shot(132, 142, T, v(21, 6, -21, 18, 6, -19), T, v(0, 7, 0, 0, 8, 0), 56, 44, 0, 0),
            shot(142, 172, T, v(-33, 9, -26, -39, 15, -28), T, v(0, 9, 0, 0, 9, 0), 84, 72, 4, 0),
        },
        { // Totale Eclips
            shot(0, 39, C, v(-1.9, 1.3, 5.4, 2.1, 1.0, 5.2), C, v(0, 1.5, .8, 0, 1.6, 1), 62, 50, 3, -3),
            shot(39, 60, C, v(3, 1.2, -6, 3.8, 1.8, -9), T, v(0, 4, 0, 0, 25, 0), 72, 86, -2, 2),
            shot(60, 97, T, v(-4, 3, -22, 3, 2, -27), T, v(0, 24, 0, 0, 27, 0), 74, 54, 0, 0),
            shot(97, 130, T, v(28, 17, -20, 31, 9, 5), T, v(0, 13, 0, 0, 14, 0), 84, 80, -3, 3),
            shot(130, 154, T, v(9, 1.5, -13, 10, 1.5, -14), T, v(0, 12, 0, 0, 20, 0), 92, 80, 5, -3),
            shot(154, 186, T, v(-39, 13, -34, -45, 21, -35), T, v(0, 14, 0, 0, 16, 0), 84, 74, 3, 0),
        },
        { // Einde der Tijden
            shot(0, 41, C, v(.6, 1.0, 6.2, -.6, 1.5, 5.0), C, v(0, 1.5, .8, 0, 1.6, 1), 60, 46, 0, 0),
            shot(41, 58, C, v(-5, 1.8, 8, -8, 3, 13), C, v(0, 2, 0, 0, 2.6, 0), 66, 78, 4, -2),
            shot(58, 104, T, v(27, 13, -20, -20, 21, -27), T, v(0, 6, 0, 0, 7, 0), 76, 72, -3, 3),
            shot(104, 146, T, v(-28, 15, -12, -22, 13, 13), T, v(0, 10, 0, 0, 11, 0), 78, 58, -4, 5),
            shot(146, 154, T, v(6.5, 11, -9.5, 5.5, 11, -8), T, v(0, 11, 0, 0, 11, 0), 42, 34, 0, 0),
            shot(154, 182, T, v(44, 14, -36, 51, 22, -37), T, v(0, 11, 0, 0, 13, 0), 84, 76, 5, 0),
            shot(182, 206, T, v(-30, 9, -26, -35, 15, -26), T, v(0, 9, 0, 0, 9, 0), 82, 72, -2, 0),
        },
        { // het oordeel: alleen van de Eerste Drager zelf
            shot(0, 220, T, v(-32, 9, -26, -36, 14, -28), T, v(0, 13, 0, 0, 13, 0), 80, 76, 0, 0),
        },
    };
    private static final Shot[] ABSORB = {
        shot(0, 44, C, v(-2.4, 1.3, 2.6, 1.6, 1.5, 2.9), C, v(0, 1.5, .5, 0, 1.55, .2), 56, 44, -3, 2),
        shot(44, 72, C, v(2.9, .7, 5.2, 3.6, 1.3, 6.4), C, v(0, 1.6, 0, 0, 2, 0), 70, 62, 4, 0),
    };

    private static final Shot[] ASCEND = {
        shot(0, 30, C, v(-2.9, .7, 3.4, 2.1, 1.1, 3.9), C, v(0, 1.3, 0, 0, 1.4, 0), 58, 52, -4, 3),
        shot(30, 64, C, v(3.6, 1.5, 4.4, -2.4, 2.4, 5.4), C, v(0, 1.5, 0, 0, 1.6, 0), 60, 46, 3, -2),
        shot(64, 86, C, v(.4, .5, 9, -.8, 1.1, 11), C, v(0, 2.1, 0, 0, 2.2, 0), 84, 74, 0, 0),
        shot(86, 120, C, v(5.5, 1.1, 7, -1.5, 3.2, 10), C, v(0, 1.9, 0, 0, 2.0, 0), 68, 60, -3, 0),
    };

    private static Casts.Active cachedFor;
    private static float cachedTime = -1;
    private static Frame cached;

    private Director() {}

    static Frame view(Casts.Active a, float t) {
        if (cached != null && cachedFor == a && cachedTime == t) return cached;
        Shot[] shots = a.skill() ? SHOTS[a.msg.scene()] : a.msg.scene() == nl.ascension.Net.TRANSFORM ? ASCEND : ABSORB;
        Shot s = shots[shots.length - 1];
        for (Shot q : shots) if (t < q.to) { s = q; break; }
        double k = Mth.clamp((t - s.from) / (s.to - s.from), 0, 1);
        double e = k * k * (3 - 2 * k) * .6 + k * .4; // zacht, maar nooit stilstaand
        Frame f = new Frame(place(a, s.pa, s.p, e), place(a, s.la, s.l, e).add(0, s.la == C && s.l[1] < 2.3 ? Math.max(0, Poses.lift(a, t)) * .85 : 0, 0), (float) Mth.lerp(e, s.fov0, s.fov1), (float) Mth.lerp(e, s.r0, s.r1));
        cachedFor = a;
        cachedTime = t;
        return cached = f;
    }

    private static Vec3 place(Casts.Active a, int anchor, double[] d, double e) {
        Vec3 o = a.msg.origin(), g = a.msg.target(), r = new Vec3(-a.forward.z, 0, a.forward.x);
        Vec3 base = anchor == C ? o : anchor == T ? g : o.lerp(g, .5);
        return base.add(r.scale(Mth.lerp(e, d[0], d[3]))).add(0, Mth.lerp(e, d[1], d[4]), 0).add(a.forward.scale(Mth.lerp(e, d[2], d[5])));
    }

    public record Place(Vec3 eye, float yaw, float pitch) {}

    /** Aangeroepen vanuit de camera-mixin; null = gewone camera. */
    public static Place camera(BlockGetter level, Entity viewer, float partial) {
        Casts.Active a = Casts.cinema();
        if (a == null || viewer != Fx.mc().player) return null;
        Frame f = view(a, Casts.time(a, partial));
        // Niet door muren of de grond: trek de camera naar het onderwerp toe.
        Vec3 near = f.eye.distanceToSqr(a.msg.origin()) < f.eye.distanceToSqr(a.msg.target()) ? a.msg.origin() : a.msg.target();
        Vec3 eye = f.eye;
        boolean wide = eye.distanceTo(near) > 6, free = false;
        // Totaalshots gaan over obstakels heen; alleen close-ups kruipen dichterbij.
        for (int up = 0; up <= (wide ? 20 : 0) && !free; up += 4) {
            Vec3 from = (wide ? f.look : near).add(0, 2.2, 0), to = f.eye.add(0, up, 0);
            HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer));
            free = hit.getType() == HitResult.Type.MISS;
            if (free) eye = to;
            else if (!wide) eye = hit.getLocation().add(from.subtract(to).normalize().scale(.35));
            else eye = f.eye.add(0, 12, 0);
        }
        // Niet in het hoge gras: dichtbij net boven de grond, verder weg boven planten en struiken.
        if (level instanceof Level l) {
            int gx = Mth.floor(eye.x), gz = Mth.floor(eye.z);
            double floor = l.getHeight(Heightmap.Types.MOTION_BLOCKING, gx, gz), need = floor + Mth.clampedLerp(1.05, 2.1, (eye.distanceTo(a.msg.origin()) - 4) / 5);
            if (eye.y < need && floor - eye.y < 8) eye = new Vec3(eye.x, need, eye.z);
        }
        Vec3 d = f.look.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90, pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        return new Place(eye, yaw, Mth.clamp(pitch, -89.5F, 89.5F));
    }
}
