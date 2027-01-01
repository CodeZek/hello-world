package nl.ascension.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import nl.ascension.Net;

/** Lichaamshoudingen van de speler tijdens een skill, als keyframes in graden. */
public final class Poses {
    /** tijd, rechterarm x/y/z, linkerarm x/y/z, rechterbeen x/z, linkerbeen x/z, romp y, hoofd x, hoogte (blokken). */
    private static final double[][][] KEYS = {
        { // Hemelse Toorn: kruis, hef de hemel op, trek hem omlaag
            k(0, -10, 0, 8, -10, 0, -8, 0, 0, 0, 0, 0, 0, 0), k(12, -75, -45, 0, -75, 45, 0, 0, 4, 0, -4, 0, 12, 0),
            k(30, -165, 0, 22, -165, 0, -22, 6, 6, -6, -6, 0, -28, .25), k(72, -178, 0, 10, -178, 0, -10, 10, 5, -14, -5, 0, -40, 1.1),
            k(79, -35, -10, 12, -35, 10, -12, -25, 8, 25, -8, 0, 22, 0), k(106, -38, -10, 14, -38, 10, -14, -25, 8, 25, -8, 0, 18, 0), k(130, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Drakeninferno: kata, leid de draak
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(10, -90, 30, 0, 40, 0, -20, -30, 8, 30, -8, 25, 0, 0), k(20, 40, 0, 20, -90, -30, 0, 30, 8, -30, -8, -25, 0, 0),
            k(34, -60, 0, 80, -60, 0, -80, -10, 14, 10, -14, 0, -10, .2), k(64, -170, 0, 40, -130, 0, -50, 8, 8, -12, -6, 15, -30, .9),
            k(82, -175, 0, 8, -60, 0, -60, 12, 6, -20, -6, 30, -25, 1.2), k(90, -80, -8, 0, 30, 0, -25, -40, 6, 40, -6, -15, 8, 0), k(118, -80, -8, 0, 30, 0, -25, -40, 6, 40, -6, -15, 5, 0), k(140, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Leviathanvloed: trek het water op, duw het vooruit
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(14, 30, 0, 40, 30, 0, -40, -14, 10, 14, -10, 0, 15, 0), k(34, -70, 0, 70, -70, 0, -70, 0, 10, 0, -10, 0, -8, .5),
            k(56, -165, 0, 30, -165, 0, -30, 10, 6, -10, -6, 0, -18, 2.0), k(68, -95, -10, 5, -95, 10, -5, -35, 6, 35, -6, 0, 5, 2.3), k(100, -90, -14, 0, -90, 14, 0, -35, 6, 35, -6, 0, 5, 1.8),
            k(106, -160, 0, 40, -160, 0, -40, 0, 8, 0, -8, 0, -20, .8), k(140, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Absoluut Nulpunt: vuist in de grond, dan een knip met de vingers
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(14, -80, -40, 0, -80, 40, 0, 0, 4, 0, -4, 0, 20, 0), k(32, -175, 0, 15, -60, 0, -40, -20, 6, 25, -6, 20, -15, .8),
            k(40, 5, 0, 18, 20, 0, -45, -75, 6, 35, -6, -10, 35, -.35), k(56, 5, 0, 18, 20, 0, -45, -75, 6, 35, -6, -10, 28, -.35), k(74, -20, 0, 8, 0, 0, -8, 0, 3, 0, -3, 0, 5, 0),
            k(92, -105, -12, 0, 0, 0, -8, 0, 3, 0, -3, 0, 0, 0), k(99, -118, -4, 0, 0, 0, -8, 0, 3, 0, -3, 0, -4, 0), k(112, -95, 0, 12, 0, 0, -8, 0, 3, 0, -3, 0, 0, 0), k(130, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Vuist van de Berg: stamp, til de berg, sla toe
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(8, -40, 0, 50, -40, 0, -50, -60, 8, 0, -8, 0, 0, .15), k(13, 15, 0, 45, 15, 0, -45, 0, 22, 0, -22, 0, 18, -.2),
            k(36, -30, 0, 60, -30, 0, -60, 0, 22, 0, -22, 0, 5, -.2), k(62, -165, 0, 30, -165, 0, -30, 0, 16, 0, -16, 0, -32, 0), k(74, -185, 0, 10, 20, 0, -40, 20, 10, -25, -8, 35, -30, 1.3),
            k(84, -20, -10, 5, 35, 0, -40, -70, 8, 40, -8, -30, 28, -.3), k(108, -20, -10, 5, 35, 0, -40, -70, 8, 40, -8, -30, 24, -.3), k(130, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Drakentornado: zwevende draai
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(12, -20, 0, 85, -20, 0, -85, -10, 10, 10, -10, 0, 0, .1), k(28, -90, 0, 90, -90, 0, -90, 15, 8, -25, -4, 0, -15, 1.6),
            k(60, -150, 0, 50, 10, 0, -60, 20, 6, -40, -4, 30, -15, 3.0), k(72, 10, 0, 60, -150, 0, -50, -40, 4, 20, -6, -30, -15, 3.1), k(84, -150, 0, 50, 10, 0, -60, 20, 6, -40, -4, 30, -15, 3.1),
            k(104, -90, -50, 0, -90, 50, 0, 25, 2, -35, -2, 0, 10, 3.3), k(113, -60, 0, 110, -60, 0, -110, 10, 14, -10, -14, 0, -15, 3), k(140, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Zonnelans: handen bij de heup, dan alles naar voren
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(14, -170, 0, 20, -170, 0, -20, 0, 6, 0, -6, 0, -30, .4), k(34, -60, 0, 100, -60, 0, -100, 0, 8, 0, -8, 0, 0, .5),
            k(56, 25, 10, 10, -35, 40, 20, -30, 10, 30, -8, 40, 0, .2), k(78, 32, 12, 12, -30, 45, 22, -35, 12, 35, -8, 45, 2, .2), k(83, -90, -16, 0, -90, 16, 0, -42, 6, 42, -6, 0, 0, .2),
            k(112, -90, -16, 0, -90, 16, 0, -42, 6, 42, -6, 0, 0, .2), k(140, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Duizend Sneden: iai-houding, en na afloop het zwaard terug
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(16, -35, -60, 0, 10, 0, -14, -35, 6, 30, -6, 25, 18, -.15), k(24, -35, -65, 0, 10, 0, -14, -45, 6, 38, -6, 30, 14, -.25),
            k(76, -30, 50, 60, 10, 0, -16, -55, 6, 42, -6, -30, 20, -.3), k(92, -45, -55, 0, 10, 0, -14, -20, 4, 20, -4, 10, 18, -.1), k(99, -38, -62, 0, 10, 0, -14, -8, 4, 8, -4, 5, 22, 0), k(130, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Singulariteit: één hand omhoog, langzaam dichtknijpen
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(18, -50, 0, 50, -50, 0, -50, 0, 4, 0, -4, 0, 12, .3), k(44, -135, -10, 5, -15, 0, -35, 8, 4, -14, -3, 15, -18, 1.6),
            k(90, -140, -10, 5, -15, 0, -40, 10, 4, -18, -3, 18, -20, 2.4), k(108, -95, -14, 0, 0, 0, -30, 12, 4, -22, -3, 5, 0, 2.4), k(113, -70, 0, 80, -70, 0, -80, 16, 10, -10, -10, 0, -18, 2.2), k(150, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
        { // Eeuwigheid: gebed, armen wijd, en het oordeel
            k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(16, -80, -42, 0, -80, 42, 0, 0, 2, 0, -2, 0, 25, .3), k(29, -85, -45, 0, -85, 45, 0, 0, 2, 0, -2, 0, 18, .7),
            k(33, -45, 0, 95, -45, 0, -95, 4, 5, -6, -5, 0, -15, 1.1), k(96, -60, 0, 90, -60, 0, -90, 6, 5, -10, -5, 0, -10, 2.6), k(104, -92, -6, 0, -20, 0, -50, 8, 5, -14, -4, 10, 0, 2.6),
            k(126, -92, -6, 0, -20, 0, -50, 8, 5, -14, -4, 10, 0, 2.6), k(136, -178, 0, 10, -178, 0, -10, 10, 5, -12, -5, 0, -35, 3.0), k(146, -30, 0, 15, -30, 0, -15, 0, 6, 0, -6, 0, 25, 2.0), k(170, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)},
    };
    private static final double[][] TAKE = {
        k(0, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0), k(14, -75, -20, 0, -75, 20, 0, 0, 3, 0, -3, 0, -5, 0), k(40, -85, -30, 0, -85, 30, 0, 0, 3, 0, -3, 0, -8, 0),
        k(48, -40, 0, 95, -40, 0, -95, 4, 6, -4, -6, 0, -30, 0), k(72, 0, 0, 5, 0, 0, -5, 0, 0, 0, 0, 0, 0, 0)};

    private static double[] k(double... v) {
        return v;
    }

    private Poses() {}

    private static double[] sample(Casts.Active a, float t) {
        double[][] keys = a.skill() ? KEYS[a.msg.scene()] : TAKE;
        int i = 0;
        while (i < keys.length - 2 && t >= keys[i + 1][0]) i++;
        double[] p = keys[i], q = keys[i + 1];
        double k = Scenes.s(p[0], q[0], t);
        double[] r = new double[p.length];
        for (int j = 0; j < r.length; j++) r[j] = Mth.lerp(k, p[j], q[j]);
        return r;
    }

    static double lift(Casts.Active a, float t) {
        double y = sample(a, t)[13];
        return y > .6 ? y + Math.sin(t * .12) * .1 : Math.max(y, -.35);
    }

    /** Aangeroepen aan het einde van HumanoidModel.setupAnim. */
    public static void apply(HumanoidModel<?> m, LivingEntity e, float bob) {
        if (!(e instanceof Player)) return;
        Casts.Active a = Casts.of(e);
        if (a == null || !a.skill() && a.msg.scene() != Net.ABSORB) return;
        float t = Casts.frozen >= 0 ? Casts.frozen : a.age + (bob - Mth.floor(bob));
        double[] v = sample(a, t);
        rot(m.rightArm, v[1], v[2], v[3]);
        rot(m.leftArm, v[4], v[5], v[6]);
        rot(m.rightLeg, v[7], 0, v[8]);
        rot(m.leftLeg, v[9], 0, v[10]);
        m.body.yRot = (float) Math.toRadians(v[11]);
        m.body.xRot = 0;
        m.head.xRot = (float) Math.toRadians(v[12]);
        m.head.yRot = 0;
        // De schouders draaien met de romp mee.
        float y = m.body.yRot;
        m.rightArm.z = Mth.sin(y) * 5;
        m.rightArm.x = -Mth.cos(y) * 5;
        m.leftArm.z = -Mth.sin(y) * 5;
        m.leftArm.x = Mth.cos(y) * 5;
        m.rightArm.yRot += y;
        m.leftArm.yRot += y;
        m.rightArm.y = m.leftArm.y = 2;
        m.body.y = m.head.y = 0;
        m.rightLeg.y = m.leftLeg.y = 12;
        m.rightLeg.z = m.leftLeg.z = .1F;
        m.hat.copyFrom(m.head);
    }

    private static void rot(ModelPart p, double x, double y, double z) {
        p.xRot = (float) Math.toRadians(x);
        p.yRot = (float) Math.toRadians(y);
        p.zRot = (float) Math.toRadians(z);
    }
}
