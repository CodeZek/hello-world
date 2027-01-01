package nl.ascension.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import nl.ascension.Net;
import nl.ascension.RingType;

/** De choreografie van alle skills. Tijd t is in ticks en loopt gelijk met SkillCast op de server. */
final class Scenes {
    private static final double TAU = Math.PI * 2;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    final Fx fx;
    final RingType ring;
    final int A, B;
    final float t;
    /** C = uitvoerder (voeten), T = doelwit (grond), F = vooruit, R = rechts. */
    final Vec3 C, T, F, R;
    final double dist, tall;
    final boolean own;
    final long seed;

    Scenes(Fx fx, Casts.Active c, float t, Vec3 caster, double tall, boolean own) {
        this.fx = fx;
        this.ring = RingType.ALL[c.msg.ring()];
        this.A = ring.colorA;
        this.B = ring.colorB;
        this.t = t;
        this.C = caster;
        this.T = c.msg.target();
        this.F = c.forward;
        this.R = new Vec3(-F.z, 0, F.x);
        this.dist = T.subtract(C).horizontalDistance();
        this.tall = tall;
        this.own = own;
        this.seed = c.msg.id();
    }

    // ---- hulpfuncties -------------------------------------------------------------------------

    static double s(double a, double b, double v) {
        v = Mth.clamp((v - a) / (b - a), 0, 1);
        return v * v * (3 - 2 * v);
    }

    static double lin(double a, double b, double v) {
        return Mth.clamp((v - a) / (b - a), 0, 1);
    }

    static double out(double v) {
        return 1 - Math.pow(1 - Mth.clamp(v, 0, 1), 3);
    }

    static double in(double v) {
        return Math.pow(Mth.clamp(v, 0, 1), 3);
    }

    /** Op tussen a-b, af tussen c-d. */
    private double env(double a, double b, double c, double d) {
        return s(a, b, t) * (1 - s(c, d, t));
    }

    private static double mix(double a, double b, double k) {
        return a + (b - a) * k;
    }

    private static Vec3 up(Vec3 v, double h) {
        return v.add(0, h, 0);
    }

    private Vec3 polar(double a, double r) {
        return F.scale(Math.cos(a) * r).add(R.scale(Math.sin(a) * r));
    }

    private Vec3 chest() {
        return up(C, tall * .68);
    }

    private double away(Vec3 at) {
        return own ? 1 : Mth.clamp(1.2 - at.distanceTo(fx.cam) / 70, 0, 1) * .55;
    }

    private void shake(double v, Vec3 at) {
        fx.shake = Math.max(fx.shake, (float) (v * away(at)));
    }

    /** Inslag: flits, schokgolven, vonken, stof en licht op het landschap. */
    private void boom(Vec3 at, double t0, double r, double power, boolean dust) {
        double d = t - t0;
        if (d < 0 || d > 44) return;
        double k = d / 44;
        fx.flash(B, Math.exp(-d * .55) * .75 * power * away(at));
        shake(Math.exp(-d * .13) * 2.2 * power, at);
        fx.light(up(at, 3), r * 3.2, A, 3.2 * power * Math.exp(-d * .1));
        fx.wave(at, r * 2.6 * out(k * 1.4), 1.1 + k * 2, A, 2.6 * power * (1 - k));
        fx.draw(Fx.DISC, Fx.SHOCK, A, B, up(at, .5)).pr(out(k * 1.5)).scale(r * 2.1).alpha(1.5 * power);
        fx.draw(Fx.SPHERE, Fx.SHIELD, A, B, at).scale(r * 1.5 * out(k * 2.4)).alpha(.9 * power * (1 - s(0, .45, k)));
        fx.sparks(Fx.BURST, A, B, up(at, .6), (int) (1700 * Math.min(1, power)), .11).p(r * 2, r * 1.1, 0, 0).pr(k).seed(seed + t0);
        fx.sparks(Fx.SPREAD, A, B, at, 900, .08).p(r * 2.2, r * .25, 0, 0).pr(k).seed(t0);
        fx.glow(A, B, up(at, 1.5), r * 2.2 * (1 - .4 * k), 1.4).alpha(1.8 * power * Math.exp(-d * .22));
        if (fx.radial < .22 * power * Math.exp(-d * .3) * away(at)) {
            fx.radial = (float) (.22 * power * Math.exp(-d * .3) * away(at));
            fx.radialAt = up(at, 2);
        }
        fx.chroma = Math.max(fx.chroma, (float) (.02 * power * Math.exp(-d * .25) * away(at)));
        if (dust) {
            Random rnd = new Random(seed * 31 + (long) t0);
            for (int i = 0; i < 16; i++) {
                double a = rnd.nextDouble() * TAU, rr = r * (.5 + rnd.nextDouble()) * out(k * 1.8 + .15);
                fx.smoke(0x3A342F, 0x9A8D7E, at.add(Math.cos(a) * rr, .8 + rnd.nextDouble() * 3 * k + k * 2, Math.sin(a) * rr), 2 + r * .33 * out(k + .2), i + t0).pr(s(.1, 1, k)).alpha(.75);
            }
        }
    }

    private void telegraph(double until) {
        if (t < 6 || t > until) return;
        fx.zone(T, ring.radius, A, lin(6, until, t), .8 * s(6, 16, t));
    }

    /** Ringen maken zich los van de armen en vormen een kring om de uitvoerder. */
    private void muster(double end) {
        if (t > end) return;
        double fade = 1 - s(end - 6, end, t);
        fx.ground(C, 3.6 * out(t / 18), Fx.SIGIL, A, 1.6 * fade);
        fx.light(chest(), 8, A, .6 * fade * s(0, 12, t));
        fx.sparks(Fx.INFLOW, A, B, chest(), 420, .035).p(4.5, 0, .018, 1).alpha(fade * s(2, 12, t));
        fx.sparks(Fx.RISE, A, B, C, 260, .035).p(2.6, 4, .012, 0).alpha(fade * s(0, 10, t));
    }

    private Fx.Draw ring(Vec3 at, double radius, double glow) {
        return fx.ring(A, B, at, radius, Math.max(.035, radius * .085), glow);
    }

    // ---- verdeling ----------------------------------------------------------------------------

    void draw(int scene) {
        switch (scene) {
            case 0 -> storm();
            case 1 -> flame();
            case 2 -> tide();
            case 3 -> frost();
            case 4 -> stone();
            case 5 -> wind();
            case 6 -> sun();
            case 7 -> shadow();
            case 8 -> theVoid();
            case 9 -> eternity();
            case Net.ABSORB -> absorb();
            case Net.DESCEND -> descend();
            case Net.DEFEAT -> defeat();
            default -> { }
        }
    }

    // ---- 1. Hemelse Toorn ---------------------------------------------------------------------

    private void storm() {
        muster(40);
        telegraph(78);
        fx.dark = (float) (.62 * env(14, 44, 108, 128));
        double rise = s(22, 54, t), gone = s(110, 126, t);
        for (int i = 0; i < 10; i++) {
            double a = i * TAU / 10 + t * .16;
            Vec3 orbit = up(C, .5 + i * .22).add(polar(a, mix(.3, 1.7, out(t / 20))));
            Vec3 stack = up(T, 9 + i * 2.7);
            double k = s(20 + i * 1.6, 44 + i * 1.8, t);
            Vec3 at = orbit.lerp(stack, k).add(0, Math.sin(k * Math.PI) * 6, 0);
            double kick = 0;
            for (int hit : ring.impacts) if (t >= hit) kick = Math.exp(-(t - hit) * .25);
            double rad = mix(.34, 2.6 + (i % 2) * 1.1 + i * .22, k) * (1 + kick * .25) * (1 + gone * 1.5);
            ring(at, rad, 1 + k * 1.3 + kick * 2).ry(t * (.1 + .02 * i)).rx((1 - k) * 1.2 + Math.sin(t * .05 + i) * .10 * k).alpha(1 - gone);
            if (k > .9 && i > 0) {
                double q = t * .3 + i * 2;
                Vec3 p = at.add(Math.cos(q) * rad, 0, Math.sin(q) * rad), o = up(T, 9 + (i - 1) * 2.7).add(Math.cos(q + 1) * rad * .85, 0, Math.sin(q + 1) * rad * .85);
                fx.bolt(A, B, p, o, .10, .3, i + seed, 1 - gone);
            }
        }
        double cloud = env(20, 50, 110, 128);
        Random r = new Random(5);
        for (int i = 0; i < 34; i++) {
            double a = r.nextDouble() * TAU + t * .012 * (1 + r.nextDouble()), d = 3 + r.nextDouble() * 19;
            double lit = Math.pow(Math.max(0, Math.sin(t * .9 + i * 2.4)), 12);
            fx.smoke(lit > .4 ? A : 0x10141D, lit > .4 ? B : 0x4A566B, up(T, 37 + r.nextDouble() * 4 - d * .12).add(Math.cos(a) * d, 0, Math.sin(a) * d), 6.5 + r.nextDouble() * 4, i).alpha(cloud * .95);
        }
        fx.light(up(T, 30), 46, A, 1.1 * cloud * (.6 + .4 * Math.sin(t * 1.7)));
        double charge = env(56, 77, 77, 79);
        fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1, 6, .06, 0).scale(.25 + .3 * charge, 36, .25 + .3 * charge).alpha(charge);
        fx.sparks(Fx.INFLOW, A, B, up(T, 21), 1400, .09).p(13, 0, .03, 1).alpha(env(40, 60, 74, 79));
        double beam = t < 78 ? 0 : Math.exp(-(t - 78) * .05) * (1 - s(108, 118, t)) * (.85 + .15 * Math.sin(t * 2.4));
        if (beam > 0) {
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.25, 7, .22, 0).scale(3.1 * beam + .2, 38, 3.1 * beam + .2).alpha(1.4);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1, 3, .3, 0).scale(1.3 * beam, 38, 1.3 * beam).alpha(1.7);
            fx.sparks(Fx.RAIN, A, B, T, 900, .07).p(4.5, 34, .09, 0).alpha(beam);
        }
        for (int n = 0; n < ring.impacts.length; n++) {
            int hit = ring.impacts[n];
            boom(T, hit, 9, n == 3 ? 1 : n == 0 ? .8 : .45, n == 0 || n == 3);
            double fade = t < hit ? 0 : Math.exp(-(t - hit) * .22);
            for (int i = 0; i < 5 && fade > .03; i++) {
                double a = i * TAU / 5 + n * .9;
                Vec3 to = T.add(polar(a, 4 + (i * 37 % 10) * .5));
                fx.bolt(A, B, up(T, 36).add(polar(a + .5, 5)), to, .30, .17, n * 10L + i + seed, fade);
                fx.light(up(to, 1), 9, B, 1.6 * fade);
            }
        }
        double crawl = env(78, 82, 112, 128);
        for (int i = 0; i < 7; i++) {
            double a = i * TAU / 7 + Math.floor(t / 5) * 1.3;
            fx.bolt(A, B, up(T, .4).add(polar(a, 2)), up(T, .3).add(polar(a + .4, 10)), .07, .28, i * 3L, crawl);
        }
        fx.ground(T, 11, Fx.CRACKS, A, 1.4 * crawl);
    }

    // ---- 2. Drakeninferno ---------------------------------------------------------------------

    private Vec3 dragon(double q) {
        // Eerst een spiraal om de uitvoerder omhoog, daarna een duik op het doelwit.
        if (q <= 66) return spiral(q);
        double j = lin(66, 88, q);
        Vec3 mid = up(T, 27), p0 = spiral(66), p1 = p0.add(p0.subtract(spiral(65.5)).scale(2 * 22 / 3.0)), p2 = mid, p3 = up(T, .5);
        double i = 1 - j;
        Vec3 dive = p0.scale(i * i * i).add(p1.scale(3 * i * i * j)).add(p2.scale(3 * i * j * j)).add(p3.scale(j * j * j));
        return q > 88 ? up(T, .5 - (q - 88) * 1.2) : dive;
    }

    private Vec3 spiral(double q) {
        double k = lin(28, 72, q);
        return up(C, .5 + 20 * k * k).add(polar(q * .17, 2.2 + 6.5 * k));
    }

    private void flame() {
        muster(44);
        telegraph(88);
        fx.dark = (float) (.45 * env(18, 46, 112, 138));
        fx.tintColor = 0xFF9A5A;
        fx.tint = (float) (.35 * env(30, 60, 110, 138));
        double spin = env(4, 26, 60, 80);
        for (int i = 0; i < 10; i++) {
            double a = i * TAU / 10 + t * .2;
            if (t < 82) ring(up(C, .9 + Math.sin(t * .1 + i) * .5 + 1.2 * s(20, 50, t)).add(polar(a, .6 + 1.9 * spin)), .36 + .15 * spin, 1.6).rx(Math.PI / 2).rz(a).alpha(1 - s(70, 82, t));
        }
        fx.sparks(Fx.TWISTER, A, B, C, 1500, .07).p(3.4, 9, .02, 1.1).alpha(env(10, 30, 62, 84));
        fx.draw(Fx.TUBE, Fx.FIRE, A, B, C).p(.6, .18, 0, 0).scale(1.9, 5 * s(12, 34, t), 1.9).pr(.1).alpha(env(12, 30, 46, 66) * .8);
        // de draak
        if (t > 28 && t < 104) {
            int n = 46;
            double grow = s(28, 46, t);
            for (int i = n - 1; i >= 1; i--) {
                double q = t - i * .62;
                if (q < 28) continue;
                Vec3 p = dragon(q), d = dragon(q + .5).subtract(p);
                if (q > 89) continue;
                double w = (1.25 * Math.sin(Math.min(1, (n - i) / (n * .75)) * Math.PI / 2)) * grow + .1;
                fx.draw(Fx.SPHERE, Fx.SCALES, A, B, p).seed(i).along(d).scale(w, w * 1.7, w);
                if (i % 3 == 0) fx.glow(A, B, p, w * 2.6, 0).alpha(.22);
                if (i % 2 == 0) {
                    Vec3 dir = d.normalize(), fin = dir.cross(dir.cross(UP)).scale(-1).normalize();
                    fx.draw(Fx.SHARD, Fx.ROCK, A, B, p.add(fin.scale(w * .55))).p(0, 2.2, 0, 0).along(fin.subtract(dir.scale(.9))).scale(w * 1.1, w * 1.9, w * 1.1);
                }
            }
            Vec3 h = dragon(t), d = dragon(t + .6).subtract(dragon(t - .2)).normalize();
            if (t < 89) head(h, d, grow);
            fx.light(h, 24, A, 2.6 * grow);
            fx.sparks(Fx.RISE, A, B, up(h, -2), 400, .09).p(2.4, 5, .04, 0);
        }
        boom(T, 88, 10, 1, true);
        boom(T, 104, 11, .75, false);
        double p = env(88, 93, 112, 138);
        if (p > 0) {
            double e = out(lin(88, 112, t));
            fx.draw(Fx.SPHERE, Fx.FIRE, A, B, up(T, 2 * e)).p(.1, -.15, 0, 0).scale(8.5 * e).pr(s(92, 126, t) * .75).alpha(1.1);
            fx.draw(Fx.SPHERE, Fx.FIRE, 0xFFB040, 0xFFFFFF, up(T, 2)).p(.5, -.1, 0, 0).scale(5 * e).pr(s(88, 112, t) * .8).alpha(1.3);
            fx.draw(Fx.TUBE, Fx.FIRE, A, B, T).p(1.9, -.05, 0, 0).scale(3.4, 22 * e, 3.4).pr(s(104, 138, t) * .7);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.3, 4, .2, 0).scale(1.7, 24 * e, 1.7).alpha(p);
            for (int i = 0; i < 10; i++) ring(up(T, 1 + i * 2.1 * e), 3.2 + i * .5 + Math.sin(t * .3 + i) * .4, 2.4).ry(t * .2 + i).rx(Math.sin(t * .12 + i) * .2).alpha(p);
            fx.sparks(Fx.TWISTER, A, B, T, 2600, .12).p(9, 24, .022, 3).alpha(p);
            fx.sparks(Fx.RISE, A, B, T, 900, .07).p(13, 15, .012, 0).alpha(p);
            fx.ground(T, 15, Fx.CRACKS, 0xFF5A14, 2 * p);
            fx.light(up(T, 6), 34, A, 2.2 * p * (.85 + .15 * Math.sin(t * 1.3)));
        }
    }

    private void head(Vec3 h, Vec3 d, double g) {
        Vec3 side = d.cross(UP).normalize(), top = side.cross(d).normalize();
        fx.draw(Fx.SPHERE, Fx.SCALES, A, B, h).along(d).scale(1.35 * g, 2.1 * g, 1.2 * g);
        fx.glow(A, B, h.add(d.scale(2.4 * g)), 2.6 * g, 1).alpha(.8);
        double jaw = .25 + .2 * Math.sin(t * .35);
        fx.draw(Fx.SHARD, Fx.ROCK, A, B, h.add(top.scale(.45 * g))).p(0, 3, 0, 0).along(d.add(top.scale(.05))).scale(3.6 * g, 4.2 * g, 3 * g);
        fx.draw(Fx.SHARD, Fx.ROCK, A, B, h.subtract(top.scale(.45 * g))).p(0, 3, 0, 0).along(d.subtract(top.scale(jaw))).scale(2.9 * g, 3.4 * g, 2.3 * g);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 o = h.add(side.scale(s * .6 * g)).add(top.scale(.8 * g));
            fx.draw(Fx.SHARD, Fx.ROCK, A, B, o).p(0, 2, 0, 0).along(d.scale(-1).add(top.scale(.7)).add(side.scale(s * .4))).scale(2.2 * g, 4.4 * g, 2.2 * g);
            fx.glow(0xFFF0A0, 0xFFFFFF, h.add(d.scale(1.5 * g)).add(side.scale(s * .62 * g)).add(top.scale(.75 * g)), .55 * g, 1).alpha(2);
            List<Vec3> w = new ArrayList<>();
            for (int i = 0; i < 12; i++) w.add(h.add(d.scale(2.6 * g - i * .75)).add(side.scale(s * (.5 + i * .22))).add(top.scale(Math.sin(t * .4 - i * .6) * .4 + .2)));
            fx.ribbon(A, B, w, .14, .02);
        }
        for (int i = 0; i < 14; i++) {
            double a = i * TAU / 14;
            Vec3 o = side.scale(Math.cos(a)).add(top.scale(Math.sin(a) * .9 + .2)), q = h.subtract(d.scale(1.1 * g)).add(o.scale(1.1 * g));
            List<Vec3> w = List.of(q, q.subtract(d.scale(1.6 * g)).add(o.scale(.9 * g)), q.subtract(d.scale((3.4 + .7 * Math.sin(t * .5 + i * 2)) * g)).add(o.scale((1 + .3 * Math.sin(t * .4 + i)) * g)));
            fx.ribbon(A, B, w, .55 * g, .03).alpha(.7);
        }
    }

    // ---- 3. Leviathanvloed --------------------------------------------------------------------

    private void tide() {
        muster(44);
        telegraph(80);
        fx.tintColor = 0x7FC4E8;
        fx.tint = (float) (.35 * env(20, 50, 112, 138));
        fx.dark = (float) (.28 * env(20, 50, 112, 138));
        double lift = s(26, 58, t), go = lin(50, 104, t);
        double travel = mix(-15, dist + 5, Math.pow(go, 1.35));
        double live = env(24, 30, 104, 122), high = 13 * lift * (1 - .75 * s(102, 122, t));
        Vec3 front = C.add(F.scale(travel)).add(0, mix(0, T.y - C.y, Mth.clamp(travel / Math.max(1, dist), 0, 1)) - .6, 0);
        double yaw = Math.atan2(F.x, F.z);
        if (live > 0) {
            double curl = mix(.05, .62, s(46, 84, t));
            for (int i = 0; i < 2; i++)
                fx.draw(Fx.WAVE, Fx.WATER, A, B, front.subtract(F.scale(i * 2.6))).p(curl * (1 - i * .35), 0, 0, 0).seed(i).ry(yaw).scale(18 - i * 2, high * (1 - i * .18), high * .95).alpha(live * .96);
            fx.light(front.add(0, high * .6, 0).add(F.scale(3)), 26, A, 1.5 * live);
            Random r = new Random(9);
            for (int i = 0; i < 26; i++) {
                double x = (r.nextDouble() * 2 - 1) * 15, j = (t * .05 + r.nextDouble()) % 1;
                fx.smoke(0xA9DCEB, 0xFFFFFF, front.add(R.scale(x)).add(F.scale(2 + j * 4)).add(0, .6 + r.nextDouble() * 1.5, 0), 1.2 + 2 * j, i).pr(j).alpha(live * lift * .55);
            }
            // De slingerende ringen trekken de golf mee.
            for (int i = 0; i < 10; i++) {
                double x = (i - 4.5) * 3.1;
                Vec3 at = front.add(R.scale(x)).add(F.scale(high * .55 + Math.sin(t * .2 + i) * .6)).add(0, high * (.92 - .012 * x * x * .35) + Math.sin(t * .24 + i * 1.3) * .5, 0);
                Vec3 from = chest().add(polar(i * TAU / 10 + t * .2, 1.4));
                double k = s(24 + i, 46 + i, t);
                ring(from.lerp(at, k), mix(.35, 1.25, k), 2).ry(yaw + t * .18).rx(Math.PI / 2).alpha(1 - s(104, 116, t));
            }
            Vec3 crest = front.add(F.scale(high * .55)).add(0, high * .9, 0);
            for (int q = -2; q <= 2; q++) fx.sparks(Fx.BURST, B, 0xFFFFFF, crest.add(R.scale(q * 6)), 260, .075).p(5, 6, 0, 0).pr((t * .045 + q * .23 + 2) % 1).seed(q + 5).alpha(lift * live);
        }
        double wet = env(52, 60, 88, 100);
        fx.draw(Fx.SPHERE, Fx.SHIELD, A, B, chest()).scale(1.9).alpha(1.3 * wet);
        boom(T, 80, 9, .5, false);
        boom(T, 90, 10, .5, false);
        boom(T, 104, 12, 1, false);
        double g = env(102, 110, 120, 140);
        if (g > 0) {
            double e = out(lin(102, 118, t));
            for (int i = 0; i < 3; i++) fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.5 + i * .5, 5, .17, 0).scale(2.2 + i * 1.3, (22 - i * 5) * e, 2.2 + i * 1.3).alpha(g * (.8 - i * .15));
            fx.sparks(Fx.BURST, A, 0xFFFFFF, up(T, 18 * e), 2600, .12).p(15, 22, 0, 0).pr(lin(106, 140, t)).seed(3);
            fx.sparks(Fx.STREAM, A, B, T, 1600, .10).p(3.2, 22, .05, 9).alpha(g);
            fx.sparks(Fx.RAIN, A, 0xFFFFFF, T, 1200, .045).p(16, 20, .05, 0).alpha(env(112, 120, 130, 140));
            for (int i = 0; i < 10; i++) ring(up(T, 1.2 + i * 2 * e), 3 + i * .45, 2).ry(t * .15).rx(Math.sin(i + t * .1) * .25).alpha(g);
            Random r = new Random(4);
            for (int i = 0; i < 18; i++) {
                double a = r.nextDouble() * TAU;
                fx.smoke(0x9CD4E6, 0xFFFFFF, up(T, 1 + r.nextDouble() * 2).add(polar(a, 5 + 7 * e * r.nextDouble())), 2.5 + 2 * e, i).pr(s(110, 140, t)).alpha(.6);
            }
        }
    }

    // ---- 4. Absoluut Nulpunt ------------------------------------------------------------------

    private void frost() {
        muster(36);
        telegraph(52);
        double cold = env(36, 62, 100, 122);
        fx.tintColor = 0xA8CCFF;
        fx.tint = (float) (.5 * cold);
        fx.desat = (float) (.45 * env(50, 70, 97, 101));
        fx.vignette = (float) (.5 * cold);
        fx.dark = (float) (.42 * cold);
        Vec3 fist = up(C, .3);
        for (int i = 0; i < 10; i++) {
            double k = s(6 + i, 26 + i, t), punch = s(36, 41, t);
            double a = i * TAU / 10 + t * .07;
            Vec3 stack = up(C, mix(1 + i * .55, .2 + i * .05, punch)).add(F.scale(.3));
            Vec3 tower = up(T, 1 + i * .95);
            double over = s(50 + i * 1.5, 72 + i * 1.5, t);
            Vec3 at = chest().add(polar(a, 1.3)).lerp(stack, k).lerp(tower, over).add(0, Math.sin(over * Math.PI) * 5, 0);
            double rad = mix(.34, mix(.5 + .12 * i, 5.6 - i * .38, over), k) * (1 + 1.2 * s(99, 106, t));
            ring(at, rad, 1.5 + over).ry(t * .06 * (i % 2 == 0 ? 1 : -1)).rx(Math.sin(t * .04 + i) * .12 * over).alpha(1 - s(100, 112, t));
        }
        double spread = out(lin(40, 74, t));
        if (t > 40) {
            fx.ground(C, 7 * spread, Fx.RIME, A, env(40, 44, 112, 130));
            fx.ground(T, 19 * spread, Fx.RIME, A, env(40, 46, 112, 130));
            fx.wave(C, spread * (dist + 16), 1, B, 2 * (1 - lin(40, 74, t)));
        }
        fx.sparks(Fx.SPREAD, A, B, fist, 1200, .06).p(9, 2, 0, 0).pr(lin(40, 66, t));
        // Snelle ijsbaan van uitvoerder naar doelwit, daarna het kristalwoud.
        Random r = new Random(11);
        int lane = 16, field = 96;
        for (int i = 0; i < lane + field; i++) {
            double x = r.nextDouble(), y = r.nextDouble(), z = r.nextDouble(), w = r.nextDouble();
            Vec3 base;
            double born, size;
            if (i < lane) {
                double q = (i + .5) / lane;
                base = C.add(F.scale(1.6 + q * (dist - 2))).add(R.scale((x - .5) * 2.2)).add(0, q * (T.y - C.y) - .3, 0);
                born = 40 + q * 11;
                size = 1.3 + y * 1.6;
            } else {
                double rr = 11.5 * Math.pow(x, .75);
                base = T.add(polar(y * TAU, rr)).add(0, -.4, 0);
                born = 50 + rr * .9 + z * 3;
                size = (9.5 - rr * .62) * (.45 + .55 * w);
                if (i < lane + 5) size = 11 - (i - lane);
            }
            double g = out(lin(born, born + 5, t)) * (1 + .12 * Math.exp(-Math.max(0, t - born - 4) * .3));
            if (t < born) continue;
            Vec3 lean = base.subtract(i < lane ? C : T).multiply(1, 0, 1).scale(i < lane ? .0 : .055).add((w - .5) * .5, 1, (z - .5) * .5);
            if (t < 100) {
                fx.draw(Fx.SHARD, Fx.ICE, A, B, base).seed(i).along(lean).scale(size * .62, size * g, size * .62);
            } else {
                double d = t - 100;
                for (int j = 0; j < (size > 4 ? 3 : 1); j++) {
                    Vec3 dir = lean.normalize().scale(size * (.25 + .3 * j)).add((x - .5) * .6 * (j + 1), .3, (z - .5) * .6 * (j + 1));
                    Vec3 fly = base.subtract(T).multiply(1, 0, 1).normalize().scale((.28 + .3 * w) * d * (1 - d * .008));
                    fx.draw(Fx.SHARD, Fx.ICE, A, B, base.add(dir).add(fly).add(0, d * (.42 + .3 * z) - d * d * .024, 0)).seed(i + j).ry(d * .2 * x + j).rx(d * .25 * w).scale(size * .32 * (1 - s(10, 28, d)));
                }
            }
        }
        fx.light(up(T, 4), 26, A, 1.5 * env(50, 60, 98, 100));
        fx.sparks(Fx.RAIN, B, 0xFFFFFF, up(T, -1), 1500, .045).p(18, 15, .006, 0).alpha(env(44, 64, 112, 128));
        for (int i = 0; i < 14; i++) fx.smoke(0xB8D8F0, 0xFFFFFF, up(T, .7).add(polar(i * TAU / 14 + t * .006, 7 + i % 4 * 2)), 3.4, i).alpha(.32 * env(52, 66, 110, 128));
        boom(T, 52, 8, .55, false);
        fx.flash(0xFFFFFF, t >= 98 && t < 100 ? .25 : 0);
        boom(T, 100, 13, 1, false);
        if (t > 100) fx.sparks(Fx.BURST, 0xFFFFFF, B, up(T, 3), 3000, .10).p(18, 9, 0, 0).pr(lin(100, 130, t)).seed(8);
    }

    // ---- 5. Vuist van de Berg -----------------------------------------------------------------

    /** Delen van de vuist: x dwars, y omhoog, z vooruit en de halve afmetingen. De knokkels wijzen omlaag. */
    private static final double[][] FIST = fist();

    private static double[][] fist() {
        List<double[]> p = new ArrayList<>();
        for (int f = 0; f < 4; f++) {
            double x = (f - 1.5) * 2.4, up = f == 0 || f == 3 ? .45 : 0;
            p.add(new double[] {x, 1.0 + up, .2, 1.16, 1.3, 2.5});
            p.add(new double[] {x, 2.7 + up, 2.9, 1.12, 1.75, 1.15});
            p.add(new double[] {x, 4.5 + up, 2.0, 1.05, 1.0, 1.4});
        }
        p.add(new double[] {0, 4.4, -1.5, 5.0, 3.3, 2.0}); // handrug
        p.add(new double[] {0, 3.8, .5, 4.5, 2.5, 1.8});
        p.add(new double[] {-5.2, 4.3, 1.4, 1.25, 1.4, 2.4}); // duim, voor de vingers langs
        p.add(new double[] {-3.3, 3.6, 4.3, 2.4, 1.1, 1.1});
        for (int y = 0; y < 6; y++) p.add(new double[] {0, 7.6 + y * 1.9, -.9, 2.9 + y * .18, 1.5, 2.5 + y * .16}); // pols
        return p.toArray(new double[0][]);
    }

    private void stone() {
        muster(40);
        telegraph(84);
        double quake = env(14, 40, 82, 84);
        shake(.35 * quake, C);
        fx.ground(C, 6 * out(lin(12, 34, t)), Fx.CRACKS, A, .8 * env(12, 20, 60, 90));
        fx.dark = (float) (.3 * env(40, 64, 90, 120));
        Random r = new Random(21);
        double fall = in(lin(72, 84, t)), height = mix(23 + Math.sin(t * .09) * .4 + 3.5 * s(62, 72, t), .9, fall);
        double yaw = Math.atan2(F.x, F.z), crumble = s(100, 124, t), scale = 1.35;
        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        for (int i = 0; i < FIST.length; i++) {
            double[] p = FIST[i];
            double a = r.nextDouble() * TAU, d = 4 + r.nextDouble() * 11, w = r.nextDouble(), late = r.nextDouble();
            Vec3 ground = T.add(polar(a, d)).add(0, -1, 0);
            double x = p[0] * scale, z = p[2] * scale;
            Vec3 fist = T.add(x * cy + z * sy, height + p[1] * scale, -x * sy + z * cy);
            double k = s(18 + late * 20, 48 + late * 18, t);
            Vec3 at = ground.lerp(fist, k).add(polar(a + k * 3, Math.sin(k * Math.PI) * 5));
            if (crumble > 0) at = at.add((w - .5) * 3 * crumble, -crumble * (p[1] * scale + 2.5), (late - .5) * 3 * crumble);
            double size = scale * 1.12 * (.35 + .65 * k) * (1 - .6 * s(.6, 1, crumble)), loose = Math.max(1 - k, crumble);
            fx.draw(Fx.BLOCK, Fx.ROCK, A, B, at).p(1.1, .05 + .09 * s(56, 72, t) * (1 - crumble), 0, 0).seed(i).ry(yaw + loose * (a * 3 + t * .05)).rx(loose * (w * 6 + t * .04)).scale(p[3] * size, p[4] * size, p[5] * size).alpha(s(14, 20, t));
        }
        // Gloed in de kieren tussen de vingers.
        double ember = s(50, 72, t) * (1 - crumble);
        for (int f = -1; f <= 1; f++) fx.draw(Fx.SPHERE, Fx.ENERGY, A, B, T.add(R.scale(-f * 2.4 * scale)).add(F.scale(1.5 * scale)).add(0, height + 2.4 * scale, 0)).ry(yaw).p(0, 3, .1, 0).scale(.5 * scale, 2.6 * scale, 2.9 * scale).alpha(1.2 * ember);
        // Ringen sluiten als armbanden om de pols.
        for (int i = 0; i < 10; i++) {
            double k = s(30 + i * 2, 58 + i * 1.4, t), a = i * TAU / 10 + t * .12;
            Vec3 from = chest().add(polar(a, 1.5)).add(0, Math.sin(a * 2) * .3, 0), wrist = T.add(0, height + (7.4 + i * .95) * scale, 0).add(F.scale(-.6 * scale));
            ring(from.lerp(wrist, k).add(0, Math.sin(k * Math.PI) * 4, 0), mix(.36, 4.1 + (i % 2) * .3, k), 1.2 + 1.3 * k).ry(t * .1 * (i % 2 == 0 ? 1 : -1)).rx((1 - k) * 1.1).alpha(1 - s(100, 112, t));
        }
        for (int i = 0; i < 22; i++) { // losse brokken rond de uitvoerder
            double a = 1.3 + r.nextDouble() * 3.7 + t * .006, d = 2.2 + r.nextDouble() * 4, h = r.nextDouble();
            double y = out(lin(12 + h * 10, 50, t)) * (1.5 + h * 4) * (1 - in(lin(72, 84, t))) - .4;
            fx.draw(Fx.STONE, Fx.ROCK, A, B, up(C, y).add(polar(a, d))).p(0, .8, 0, 0).seed(i).ry(t * .05 + i).rx(i).scale(.16 + h * .32).alpha(env(10, 14, 84, 90));
        }
        fx.sparks(Fx.RISE, A, B, T, 900, .06).p(12, 20, .012, 0).alpha(env(20, 40, 70, 84));
        if (fall > 0 && t < 84) for (int i = 0; i < 8; i++) { // snelheidsstrepen
            Vec3 b = T.add(polar(i * TAU / 8, 5)).add(0, height, 0);
            fx.ribbon(A, B, List.of(b, up(b, 9), up(b, 20)), .16, .01).alpha(fall * 1.5);
        }
        fx.light(T.add(0, height - 1, 0), 22, A, 1.8 * env(50, 70, 100, 118));
        boom(T, 84, 14, 1.15, true);
        double q = env(84, 86, 108, 130);
        fx.ground(T, 21 * out(lin(84, 92, t)), Fx.CRACKS, A, 2.1 * q);
        if (t > 84) {
            double d = t - 84;
            for (int i = 0; i < 46; i++) {
                double a = r.nextDouble() * TAU, v = .25 + r.nextDouble() * .5, u = .5 + r.nextDouble() * .75, z = r.nextDouble();
                double y = u * d - .034 * d * d;
                if (y < -1.5) continue;
                fx.draw(Fx.STONE, Fx.ROCK, A, B, up(T, .5 + y).add(polar(a, 4 + v * d))).p(0, .8 * (1 - lin(0, 30, d)), 0, 0).seed(i).ry(d * .2 * z).rx(d * .3).scale(.3 + z * .8);
            }
            for (int i = 0; i < 14; i++) { // opgestuwde rotspunten
                double a = i * TAU / 14 + z(i) * .3, e = out(lin(84 + i % 3, 89 + i % 3, t)) * (1 - s(112, 130, t));
                Vec3 dir = polar(a, .55).add(0, 1, 0);
                fx.draw(Fx.SHARD, Fx.ROCK, A, B, T.add(polar(a, 9 + 3 * z(i + 5))).add(0, -.5, 0)).p(0, 1.2 * q, 0, 0).seed(i).along(dir).scale(5.2, (4.5 + 4 * z(i)) * e, 5.2);
            }
        }
    }

    private static double z(int i) {
        return Mth.frac(Math.sin(i * 12.9898) * 43758.5453);
    }

    // ---- 6. Drakentornado ---------------------------------------------------------------------

    private void wind() {
        muster(40);
        telegraph(60);
        double life = env(28, 52, 112, 124), tight = s(100, 112, t) * (1 - s(112, 115, t));
        fx.dark = (float) (.35 * env(24, 50, 112, 136));
        double h = 27 * out(lin(28, 60, t)), w = (1 - .7 * tight) * (1 + 1.6 * s(112, 122, t));
        for (int i = 0; i < 4; i++) {
            fx.draw(Fx.TUBE, Fx.WIND, A, B, T).p(3.2 - i * .3, 0, 0, 0).seed(i).ry(t * (.16 + i * .05)).scale((1.5 + i * .95) * w, h * (1 - i * .08), (1.5 + i * .95) * w).alpha(life * (1 - i * .1));
        }
        fx.sparks(Fx.TWISTER, A, B, T, 3000, .075).p(11 * w, h + 1, .018, 2 * w).alpha(life);
        fx.sparks(Fx.TWISTER, 0x3E7A3A, 0x9BD36B, T, 420, .17).p(13 * w, h * .9, .012, 3.5 * w).alpha(life * .8);
        for (int i = 0; i < 10; i++) {
            double k = s(18 + i * 2, 46 + i * 1.5, t), a = i * TAU / 10 + t * .15, y = 1.6 + i * h * .098;
            Vec3 from = up(C, 1 + i * .2).add(polar(a, 1.5)), sway = polar(t * .11 + i * .55, .9 * k);
            ring(from.lerp(up(T, y).add(sway), k).add(0, Math.sin(k * Math.PI) * 3, 0), mix(.35, (1.9 + i * .86) * w, k), 1.6 + tight * 3).ry(t * .3).rx(.16 * Math.sin(t * .17 + i * .9) * k).rz(.12 * k).alpha(1 - s(114, 126, t));
        }
        Random r = new Random(31);
        for (int i = 0; i < 40; i++) {
            double q = (r.nextDouble() + t * (.006 + .006 * r.nextDouble())) % 1, a = r.nextDouble() * TAU + t * (.34 - .17 * q), rr = (2.6 + 8 * q) * w * (.9 + .3 * r.nextDouble());
            fx.draw(Fx.STONE, Fx.ROCK, A, B, up(T, q * h).add(polar(a, rr))).p(0, .3, 0, 0).seed(i).ry(t * .2 + i).rx(t * .15 * r.nextDouble()).scale(.2 + .5 * r.nextDouble()).alpha(life * (1 - s(.85, 1, q)));
        }
        for (int i = 0; i < 20; i++) {
            double a = i * TAU / 20 + t * .09;
            fx.smoke(0x6F7F74, 0xD8E6DC, up(T, .9).add(polar(a, (5.5 + i % 3 * 1.8) * w)), 2.9, i).alpha(.4 * life);
        }
        fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.4, 5, .25, 0).scale(.9 + .5 * tight, h, .9 + .5 * tight).alpha(life * (.35 + tight));
        for (int n = 0; n < 3; n++) {
            int hit = ring.impacts[n];
            slashes(up(T, 3.5 + n * 2), hit, 7, 9, A, B);
            boom(T, hit, 7, .35, false);
        }
        fx.light(up(T, 9), 32, A, 1.5 * life);
        fx.sparks(Fx.INFLOW, A, B, up(T, 8), 1600, .1).p(18, 0, .05, 1).alpha(env(98, 104, 110, 113));
        boom(T, 112, 13, 1, true);
        if (t > 112) {
            double d = lin(112, 138, t);
            for (int i = 0; i < 5; i++) fx.draw(Fx.DISC, Fx.SHOCK, A, B, up(T, 2 + i * 4.5)).pr(out(d * 1.3)).scale(17 - i * 1.5).alpha(1.1);
            fx.sparks(Fx.BURST, A, B, up(T, 9), 2600, .1).p(24, 3, 0, 0).pr(d).seed(4);
        }
    }

    /** Waaier van sikkelvormige sneden rond een punt. */
    private void slashes(Vec3 at, double t0, int n, double size, int a, int b) {
        double d = t - t0;
        if (d < -1 || d > 13) return;
        Random r = new Random((long) (t0 * 97) + seed);
        for (int i = 0; i < n; i++) {
            double q = lin(i * .35, 7 + i * .5, d + 1);
            fx.draw(Fx.ARC, Fx.CUT, a, b, at).pr(q * 1.35).ry(r.nextDouble() * TAU).rx((r.nextDouble() - .5) * 2.4).rz((r.nextDouble() - .5) * 2).scale(size * (.7 + .5 * r.nextDouble()) * (1 + .15 * q)).alpha(1.7 * (1 - s(.55, 1, q)));
        }
    }

    // ---- 7. Zonnelans -------------------------------------------------------------------------

    private void sun() {
        muster(44);
        telegraph(82);
        Vec3 from = up(C, tall * .78), aim = up(T, 1).subtract(from).normalize();
        double reach = up(T, 1).distanceTo(from);
        double ready = s(22, 52, t), gone = s(114, 132, t), fire = env(82, 84, 110, 118), charge = env(30, 80, 82, 86);
        fx.dark = (float) (.58 * env(20, 60, 112, 136));
        // Zonnerad achter de uitvoerder
        Vec3 back = from.subtract(aim.scale(1.7));
        double wheel = env(16, 40, 112, 130);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, back).pr(s(14, 44, t)).along(aim).ry(t * .012).scale(3.4 + .25 * Math.sin(t * .1)).alpha(wheel);
        fx.glow(A, B, back, 4.6 * wheel, 2.4).alpha(.55 * wheel);
        for (int i = 0; i < 12; i++) {
            double a = i * TAU / 12 + t * .012;
            Vec3 x = aim.cross(UP).normalize(), y = x.cross(aim), d = x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
            fx.draw(Fx.SHARD, Fx.METAL, A, B, back.add(d.scale(3.5))).p(0, 1.2, 0, 0).along(d).scale(1.5, (i % 2 == 0 ? 1.9 : 1.1) * wheel, 1.5).alpha(wheel);
        }
        // Loop van ringen
        for (int i = 0; i < 10; i++) {
            double a = i * TAU / 10 + t * .2, k = s(18 + i * 2, 46 + i * 1.5, t);
            double recoil = t < 82 ? 0 : Math.exp(-((t - 82) % 7) * .5) * .5 * fire;
            Vec3 orbit = chest().add(polar(a, 1.5)), barrel = from.add(aim.scale(1.9 + i * 1.05 - recoil));
            double rad = mix(.35, .75 + i * .24 + .12 * Math.sin(t * .3 - i) * charge, k) * (1 + gone);
            ring(orbit.lerp(barrel, k), rad, 1 + 2.3 * charge * (Math.sin(t * .5 - i * .7) * .5 + .5) + 2.5 * fire).along(k > .02 ? UP.lerp(aim, k) : UP).ry(t * .12 * (i % 2 == 0 ? 1 : -1)).alpha(1 - gone);
        }
        Vec3 core = from.add(aim.scale(1.3));
        double orb = (.25 + 1.15 * s(34, 80, t)) * (1 - s(110, 122, t)) * s(28, 36, t);
        fx.draw(Fx.SPHERE, Fx.FIRE, A, B, core).p(1.2, -.35, 0, 0).scale(orb).alpha(1.3);
        fx.glow(A, 0xFFFFFF, core, orb * 4.2, 2).alpha(.9 * (orb > 0 ? 1 : 0) * (1 - .5 * fire));
        fx.sparks(Fx.INFLOW, A, B, core, 2200, .06).p(9, 0, .03, 1).alpha(charge);
        fx.light(core, 24, A, 2.4 * Math.max(charge, fire));
        if (fire > 0) {
            double head = out(lin(81, 86, t)), len = (reach + 9) * head, pulse = 1 + .13 * Math.sin(t * 2.2);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, core).along(aim).p(1.5, 9, .35, 0).scale(1.9 * fire * pulse, len, 1.9 * fire * pulse).alpha(1.5);
            fx.draw(Fx.TUBE, Fx.ENERGY, 0xFFE9A0, 0xFFFFFF, core).along(aim).p(1.3, 4, .5, 0).scale(.95 * fire * pulse, len, .95 * fire * pulse).alpha(2);
            fx.sparks(Fx.STREAM, A, B, core, 2200, .08).along(aim).p(2.6, len, .07, 11).alpha(fire);
            for (int i = 1; i <= 3; i++) fx.light(core.add(aim.scale(reach * i / 4)), 15, A, 1.9 * fire);
            fx.draw(Fx.SPHERE, Fx.FIRE, A, B, up(T, 1)).p(.2, -.3, 0, 0).scale((4.5 + lin(84, 112, t) * 4) * fire * pulse).alpha(1.2);
            fx.radial = Math.max(fx.radial, (float) (.05 * fire * away(T)));
            fx.radialAt = up(T, 1);
            shake(.55 * fire, T);
        }
        for (int n = 0; n < 4; n++) boom(T, ring.impacts[n], 9, n == 0 ? .7 : .38, n == 0);
        boom(T, 110, 13, 1.1, true);
        fx.ground(T, 15 * out(lin(82, 100, t)), Fx.CRACKS, 0xFF9A20, 2.2 * env(83, 88, 118, 140));
        fx.sparks(Fx.RISE, A, B, T, 1200, .07).p(13, 13, .014, 0).alpha(env(84, 92, 122, 140));
    }

    // ---- 8. Duizend Sneden --------------------------------------------------------------------

    private void shadow() {
        muster(34);
        telegraph(50);
        double dome = out(lin(20, 44, t)), burst = lin(100, 118, t);
        fx.dark = (float) (.86 * env(16, 42, 99, 110));
        fx.tintColor = 0x9C7BFF;
        fx.tint = (float) (.4 * env(20, 44, 99, 112));
        fx.desat = (float) (.5 * env(76, 84, 98, 100));
        fx.vignette = (float) (.6 * env(16, 40, 100, 120));
        if (t > 20 && burst < 1) fx.draw(Fx.SPHERE, Fx.DOME, A, B, T).scale(15.5 * dome * (1 + .25 * burst)).pr(burst * 1.15).alpha(s(20, 26, t));
        for (int i = 0; i < 12; i++) fx.smoke(0x07040D, 0x3A2460, up(C, .5).add(polar(i * TAU / 12 + t * .05, 1 + 2.2 * out(t / 24))), 1.8, i).alpha(env(4, 16, 34, 50));
        for (int i = 0; i < 10; i++) {
            double a = i * TAU / 10 + t * .05, k = s(20 + i, 44 + i, t);
            Vec3 at = chest().add(polar(a * 2, 1.3)).lerp(up(T, 4.2 + Math.sin(a * 2) * 2.4).add(polar(a, 10.5)), k);
            ring(at, mix(.35, 1.5, k), 1.8).along(k > .3 ? up(T, 3).subtract(at) : UP).alpha(1 - s(100, 108, t));
        }
        for (int n = 0; n < 5; n++) {
            slashes(up(T, 2.5), ring.impacts[n], 9, 7.5, A, B);
            boom(T, ring.impacts[n], 6, .22, false);
            // schim die door het veld schiet
            double d = lin(ring.impacts[n] - 3, ring.impacts[n] + 2, t);
            if (d > 0 && d < 1) {
                double a = n * 2.4;
                Vec3 p = up(T, 1.4).add(polar(a, 11)), q = up(T, 1.4).add(polar(a + Math.PI + .5, 11));
                List<Vec3> line = new ArrayList<>();
                for (int i = 0; i <= 10; i++) line.add(p.lerp(q, Math.max(0, d - i * .045)));
                fx.ribbon(A, B, line, .9, .05).alpha(1.6);
            }
        }
        // Stilte. Alle sneden hangen in de lucht en lichten in één keer op.
        double hang = env(74, 80, 100, 104), lit = Math.exp(-Math.abs(t - 100) * .6);
        Random r = new Random(77);
        for (int i = 0; i < 46 && hang > 0; i++) {
            Vec3 c = up(T, 1 + r.nextDouble() * 5.5).add((r.nextDouble() - .5) * 11, 0, (r.nextDouble() - .5) * 11);
            Vec3 d = new Vec3(r.nextDouble() - .5, (r.nextDouble() - .5) * .9, r.nextDouble() - .5).normalize().scale(4 + r.nextDouble() * 7);
            double born = s(74 + i * .28, 76 + i * .28, t);
            fx.ribbon(B, 0xFFFFFF, List.of(c.subtract(d), c.subtract(d.scale(.3)), c.add(d.scale(.3)), c.add(d.scale(born * 2 - 1))), .03 + .22 * lit, .01).alpha(hang * born * (.45 + 2.2 * lit));
        }
        fx.light(up(T, 4), 18, A, env(44, 52, 98, 100) * .9);
        boom(T, 100, 14, 1.1, false);
        if (t > 100) {
            fx.flash(B, .5 * Math.exp(-(t - 100) * .5));
            fx.sparks(Fx.BURST, A, B, up(T, 4), 3000, .12).p(20, 4, 0, 0).pr(lin(100, 130, t)).seed(2);
            for (int i = 0; i < 4; i++) fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1, 5, .2, 0).rx((i - 1.5) * .22).scale(.7, 24 * out(lin(100, 108, t)), .7).alpha(1 - s(104, 122, t));
        }
    }

    // ---- 9. Singulariteit ---------------------------------------------------------------------

    private void theVoid() {
        muster(42);
        telegraph(112);
        double grow = s(40, 92, t), crush = in(lin(100, 111, t)), alive = env(36, 42, 110, 112);
        Vec3 O = up(T, 8);
        double rad = 3.5 * grow * (1 - .96 * crush) * (1 + .03 * Math.sin(t * .8));
        fx.dark = (float) (.72 * env(30, 76, 111, 114));
        fx.desat = (float) (.3 * env(60, 90, 110, 112));
        if (alive > 0) {
            fx.lensAt = O;
            fx.lensRadius = (float) (rad * 1.35);
            fx.lensPower = (float) (.55 * alive * grow);
            fx.draw(Fx.SPHERE, Fx.VOID, A, B, O).scale(rad);
            double tilt = .32 + .08 * Math.sin(t * .03), disc = rad * 3.9;
            fx.draw(Fx.DISC, Fx.ACCRETION, A, B, O).rx(tilt).rz(.18).ry(t * .03).p(.30, 0, 0, 0).scale(disc).alpha(alive * .85);
            // het licht dat over de bovenkant wordt gebogen
            fx.draw(Fx.TORUS, Fx.ENERGY, A, B, O).p(.10, 0, 0, 0).rx(Math.PI / 2 + .12).scale(rad * 1.32).alpha(alive * .6);
            
            fx.sparks(Fx.INFLOW, A, B, O, 2000, .08).p(22, 0, .022, .5).alpha(alive * grow * .6);
            fx.sparks(Fx.INFLOW, B, 0xFFFFFF, O, 500, .05).p(10, 0, .05, .15).alpha(alive * grow * .6);
            shake(.5 * grow + 1.1 * crush, T);
            fx.radial = (float) (.05 * crush * away(T));
            fx.radialAt = O;
        }
        for (int i = 0; i < 10; i++) {
            double a = i * TAU / 10 + t * .14, k = s(18 + i * 1.6, 46 + i * 1.6, t);
            Vec3 from = chest().add(polar(a, 1.5));
            double size = mix(.35, (8 + i * .7) * (1 - .93 * crush) * (1 + 3 * s(112, 124, t)), k);
            fx.ring(A, B, from.lerp(O, k).add(0, Math.sin(k * Math.PI) * 4, 0), size, Math.max(.035, size * mix(.085, .028, k)), .8 + 2.4 * crush).ry(i * .63 + t * .03 * k).rx(k * (t * (.045 + .006 * i) + i * .7)).rz(k * i * .5).alpha(1 - s(113, 126, t));
        }
        Random r = new Random(51);
        for (int i = 0; i < 44; i++) {
            double born = 44 + r.nextDouble() * 44, life = 24 + r.nextDouble() * 14, q = lin(born, born + life, t), a = r.nextDouble() * TAU, far = 6 + r.nextDouble() * 9, z = r.nextDouble();
            if (q <= 0 || q >= 1) continue;
            Vec3 at = T.add(polar(a + q * q * 4.5, far * (1 - q * q))).add(0, -.5 + 8.5 * Math.pow(q, 1.3), 0);
            fx.draw(Fx.STONE, Fx.ROCK, A, B, at).p(0, .4 + 2 * q, 0, 0).seed(i).ry(t * .1 + i).rx(t * .08).scale((.3 + z * .9) * (1 - s(.7, 1, q)));
        }
        fx.light(O, 26, A, 1.6 * alive * grow);
        fx.ground(T, 15 * grow, Fx.CRACKS, A, 1.1 * alive);
        // Eén tel stilte, dan de supernova.
        if (t >= 110 && t < 112) fx.dark = .95F;
        boom(O, 112, 15, 1.3, false);
        boom(T, 113, 15, .8, true);
        if (t > 112) {
            double d = lin(112, 148, t), e = out(d * 2), f = 1 - s(.3, 1, d);
            fx.flash(0xFFFFFF, .95 * Math.exp(-(t - 112) * .28) * away(T));
            fx.draw(Fx.SPHERE, Fx.FIRE, A, B, O).p(-.6, -.2, 0, 0).scale(13 * e).pr(d * 1.1).alpha(1.3);
            for (int i = 0; i < 2; i++) fx.draw(Fx.TUBE, Fx.ENERGY, A, B, O).rx(i * Math.PI + .25).p(2.2, 5, .3, 0).scale(1.6 * f, 42 * e, 1.6 * f).alpha(1.6 * f);
            fx.draw(Fx.DISC, Fx.SHOCK, A, B, O).rx(.32).rz(.18).pr(e).scale(36).alpha(1.8 * f);
            fx.draw(Fx.DISC, Fx.SHOCK, B, 0xFFFFFF, O).rx(.32).rz(.18).pr(e * .75).scale(34).alpha(1.2 * f);
            fx.sparks(Fx.BURST, A, B, O, 3000, .15).p(34, 2, 0, 0).pr(d).seed(6);
            fx.sparks(Fx.RAIN, A, B, T, 1200, .06).p(20, 20, .01, 0).alpha(env(120, 130, 138, 150));
        }
    }

    // ---- 10. Eeuwigheid -----------------------------------------------------------------------

    private void eternity() {
        muster(36);
        telegraph(146);
        double stop = env(30, 36, 145, 148);
        fx.desat = (float) (.92 * stop);
        fx.dark = (float) (.5 * env(30, 60, 144, 150));
        fx.vignette = (float) (.35 * stop);
        Vec3 from = chest();
        if (t >= 30) fx.wave(C, 70 * out(lin(30, 50, t)), 2.5, B, 2.5 * (1 - lin(30, 52, t)));
        if (t >= 30 && t < 50) fx.draw(Fx.SPHERE, Fx.SHIELD, A, B, from).scale(34 * out(lin(30, 50, t))).alpha(1.1 * (1 - lin(36, 50, t)));
        fx.flash(0xFFFFFF, t < 30 ? 0 : .6 * Math.exp(-(t - 30) * .5) * away(C));
        // Wijzerplaat achter de uitvoerder
        Vec3 dial = up(C, 4.2).subtract(F.scale(3.2));
        double plate = env(14, 44, 142, 156);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, dial).pr(s(12, 46, t)).along(F).ry(t < 30 ? t * .05 : 1.5).scale(6.4).alpha(1.1 * plate);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, dial.subtract(F.scale(.6))).pr(s(18, 52, t)).along(F).ry(-.4).scale(9.4).alpha(.45 * plate).seed(3);
        for (int i = 0; i < 12; i++) {
            double a = i * TAU / 12;
            Vec3 d = R.scale(Math.cos(a)).add(0, Math.sin(a), 0);
            fx.draw(Fx.SHARD, Fx.METAL, A, B, dial.add(d.scale(6.6))).p(0, 1.5, 0, 0).along(d).scale(2, (i % 3 == 0 ? 2.4 : 1.3) * plate, 2).alpha(plate);
        }
        fx.light(dial, 24, A, 1.5 * plate);
        // Tien ringen worden er honderd, allemaal op het doelwit gericht.
        int many = 100;
        for (int i = 0; i < many; i++) {
            double g = i * 2.39996, h = .12 + .86 * ((i + .5) / many), rr = Math.sqrt(1 - h * h), far = 15 + (i % 4) * 1.1;
            Vec3 post = T.add(Math.cos(g) * rr * far, h * far + 1.5, Math.sin(g) * rr * far), focus = up(T, 1.5);
            double born = s(40 + i * .32, 52 + i * .32, t);
            if (born <= 0) continue;
            int wave = i % 5;
            double hit = ring.impacts[wave], fly = in(lin(hit - 9, hit + (i / 5) * .12, t));
            if (fly >= 1) continue;
            Vec3 home = from.add(polar(i * TAU / 10 + t * .1, 1.6)), at = home.lerp(post, born).lerp(focus, fly);
            Vec3 dir = focus.subtract(at);
            double wind = s(hit - 18, hit - 9, t);
            ring(at.subtract(dir.normalize().scale(wind * 1.4 * (1 - fly))), (.35 + .75 * born) * (1 - .25 * fly), 1 + 2.5 * wind).along(dir).ry(t * (.05 + .5 * wind)).alpha(born);
            if (fly > 0) fx.ribbon(A, B, List.of(at, at.lerp(post, .2 * fly), at.lerp(post, .6 * fly)), .30, .01).alpha(1.5);
            else if (wind > 0 && i % 3 == 0) fx.glow(A, B, at, 1.5 * wind, 1).alpha(.8 * wind);
        }
        for (int n = 0; n < 5; n++) boom(T, ring.impacts[n], 9, .42, n == 0);
        // De laatste ring daalt neer en sluit zich.
        double give = s(112, 130, t), drop = in(lin(132, 146, t));
        if (give > 0 && t < 160) {
            double R0 = mix(13, 10.5, drop) * (1 + 1.2 * s(146, 158, t));
            Vec3 at = up(T, mix(25, .8, drop));
            fx.ring(A, B, at, R0 * give, 1.05 * give, 1.6 + 2.5 * s(128, 146, t)).ry(t * .03).alpha(1 - s(148, 160, t));
            fx.ring(A, B, at, R0 * .78 * give, .4, 2.5).ry(-t * .05).alpha(1 - s(148, 160, t));
            fx.draw(Fx.DISC, Fx.RUNE, A, B, at).pr(s(114, 134, t)).ry(t * .02).scale(R0 * .76).alpha(1.4 * (1 - s(146, 152, t)));
            fx.light(at, 32, A, .8 * give);
            fx.sparks(Fx.RAIN, A, B, T, 1500, .07).p(11, 25, .04, 0).alpha(.55 * give * (1 - s(144, 148, t)));
        }
        boom(T, 146, 17, 1.4, true);
        if (t > 146) {
            double d = lin(146, 170, t), f = 1 - s(.45, 1, d), e = out(d * 3);
            fx.flash(0xFFF4D0, .95 * Math.exp(-(t - 146) * .24) * away(T));
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.15, 6, .25, 0).scale(7.5 * f + .1, 60 * e, 7.5 * f + .1).alpha(1.5 * f);
            fx.draw(Fx.TUBE, Fx.ENERGY, 0xFFF0B0, 0xFFFFFF, T).p(1, 3, .4, 0).scale(3.4 * f + .1, 60 * e, 3.4 * f + .1).alpha(1.8 * f);
            for (int i = 0; i < 10; i++) ring(up(T, 2 + i * 4.2 * e), 8 + i * .7 + 9 * in(d), 3).ry(t * .1).alpha(f);
            fx.ground(T, 24 * e, Fx.CRACKS, A, 2.2 * f);
            fx.sparks(Fx.BURST, A, B, up(T, 3), 3000, .16).p(32, 5, 0, 0).pr(d).seed(1);
            fx.sparks(Fx.STREAM, A, B, T, 2400, .1).p(8, 46, .05, 8).alpha(f);
        }
    }

    // ---- ring opnemen, bewaker verschijnt, bewaker verslagen ----------------------------------

    private void absorb() {
        double f = 1 - s(58, 70, t), pop = t - 44;
        fx.ground(C, 3.4 * out(t / 16), Fx.SIGIL, A, 1.8 * f);
        fx.dark = (float) (.5 * env(4, 18, 50, 68));
        Vec3 at = up(C, tall * .75).add(F.scale(1.1));
        if (t < 46) {
            double k = in(lin(34, 45, t));
            Vec3 p = at.add(0, .55 * Math.sin(Math.min(1, t / 30) * Math.PI / 2), 0).lerp(chest(), k);
            ring(p, .55 * (1 - .6 * k), 2.6).ry(t * .22 + in(t / 44) * 9).rx(Math.PI / 2 - .25);
            fx.glow(A, B, p, 1.5 + .7 * Math.sin(t * .3), 2).alpha(.8 * s(4, 20, t));
            fx.sparks(Fx.INFLOW, A, B, p, 1100, .03).p(4, 0, .03, 1).alpha(s(6, 20, t));
            fx.light(p, 12, A, 2 * s(0, 16, t));
        }
        if (pop >= 0) {
            fx.flash(B, .55 * Math.exp(-pop * .4) * away(C));
            fx.wave(C, 12 * out(pop / 24), .8, A, 2 * f);
            fx.draw(Fx.DISC, Fx.SHOCK, A, B, up(C, .2)).pr(out(pop / 24)).scale(7).alpha(1.3);
            fx.sparks(Fx.BURST, A, B, chest(), 1600, .045).p(7, 2, 0, 0).pr(pop / 26);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, C).p(1, 4, .16, 0).scale(.9 * f, 15 * out(pop / 8), .9 * f).alpha(f);
            fx.light(chest(), 18, A, 2.5 * f);
            shake(.9 * Math.exp(-pop * .2), C);
        }
    }

    private void descend() {
        Vec3 sky = up(T, 27);
        double open = env(0, 18, 46, 62);
        fx.dark = (float) (.5 * env(2, 24, 46, 64) * (own ? 1 : .9));
        fx.draw(Fx.DISC, Fx.RUNE, A, B, sky).pr(s(0, 22, t)).ry(t * .02).scale(9 * open).alpha(1.6 * open);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, up(sky, 1.5)).pr(s(4, 26, t)).ry(-t * .03).scale(13 * open).alpha(.7 * open).seed(4);
        fx.ring(A, B, sky, 9.4 * open, .45, 2.5).ry(t * .05).alpha(open);
        fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.5, 6, -.14, 0).scale(1.3 * open, 27, 1.3 * open).alpha(.75 * env(12, 24, 44, 56));
        fx.sparks(Fx.RAIN, A, B, T, 1200, .06).p(6, 26, .03, 0).alpha(env(10, 24, 42, 54));
        fx.light(up(T, 5), 26, A, 1.5 * open);
        fx.zone(T, 5 * ring.scale, A, lin(0, 44, t), t < 44 ? .9 : 0);
        double drop = in(lin(30, 44, t));
        if (t > 30 && t < 45) {
            Vec3 p = up(T, 27 * (1 - drop));
            fx.ribbon(A, B, List.of(p, up(p, 5), up(p, 12)), 1.5, .05).alpha(1.4);
            fx.glow(A, B, up(p, 1.5), 5, 1.5);
        }
        boom(T, 44, 8, .8, true);
        fx.ground(T, 11 * out(lin(44, 50, t)), Fx.CRACKS, A, 1.8 * env(44, 45, 60, 86));
    }

    private void defeat() {
        double f = 1 - s(74, 92, t), rise = s(8, 58, t);
        Vec3 heart = up(C, tall * .55);
        fx.ground(C, 6 * out(t / 24), Fx.SIGIL, A, 1.6 * f);
        Random r = new Random(13);
        for (int i = 0; i < 16; i++) { // licht breekt door het pantser
            double k = s(6 + i * 2.6, 12 + i * 2.6, t) * (1 - s(60, 66, t));
            Vec3 d = new Vec3(r.nextDouble() - .5, r.nextDouble() * .9 - .25, r.nextDouble() - .5).normalize();
            fx.ribbon(A, B, List.of(heart, heart.add(d.scale(2 * k)), heart.add(d.scale((5 + 4 * r.nextDouble()) * k))), .10, .45).alpha(.75 * k);
        }
        fx.glow(A, B, heart, 2 + 5 * rise, 2).alpha(env(4, 30, 58, 66));
        fx.sparks(Fx.INFLOW, A, B, heart, 1200, .05).p(8, 0, .03, 1).alpha(env(10, 30, 54, 62));
        fx.sparks(Fx.RISE, A, B, C, 900, .06).p(3, 12, .016, 0).alpha(f * s(6, 30, t));
        fx.light(heart, 20, A, 2.2 * rise * f);
        shake(.5 * env(20, 56, 58, 62), C);
        boom(heart, 60, 9, .8, false);
        if (t > 60) fx.draw(Fx.TUBE, Fx.ENERGY, A, B, C).p(1, 5, .2, 0).scale(1.5 * f, 46 * out(lin(60, 68, t)), 1.5 * f).alpha(1.4 * f);
    }
}
