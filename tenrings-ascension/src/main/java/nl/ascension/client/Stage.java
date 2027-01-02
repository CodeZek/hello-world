package nl.ascension.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import nl.ascension.Net;
import nl.ascension.RingType;

/** Gereedschap voor alle scènes. Tijd t is in ticks en loopt gelijk met SkillCast op de server. */
abstract class Stage {
    static final double TAU = Math.PI * 2;
    static final Vec3 UP = new Vec3(0, 1, 0);

    final Fx fx;
    final RingType ring;
    final int A, B;
    final float t;
    /** C = uitvoerder (voeten), T = doelwit (grond), F = vooruit, R = rechts. */
    final Vec3 C, T, F, R;
    final double dist, tall;
    final boolean own;
    final long seed;
    /** Ringlevel; bij een faseovergang de nieuwe fase, bij een level-up het nieuwe level. */
    final int rank;

    Stage(Fx fx, Casts.Active c, float t, Vec3 caster, double tall, boolean own) {
        this.fx = fx;
        this.ring = RingType.of(c.msg.ring());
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
        this.rank = c.msg.level();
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
    double env(double a, double b, double c, double d) {
        return s(a, b, t) * (1 - s(c, d, t));
    }

    static double mix(double a, double b, double k) {
        return a + (b - a) * k;
    }

    static Vec3 up(Vec3 v, double h) {
        return v.add(0, h, 0);
    }

    Vec3 polar(double a, double r) {
        return F.scale(Math.cos(a) * r).add(R.scale(Math.sin(a) * r));
    }

    Vec3 chest() {
        return up(C, tall * .68);
    }

    double away(Vec3 at) {
        return own ? 1 : Mth.clamp(1.2 - at.distanceTo(fx.cam) / 70, 0, 1) * .55;
    }

    void shake(double v, Vec3 at) {
        fx.shake = Math.max(fx.shake, (float) (v * away(at)));
    }

    /** Inslag: flits, schokgolven, vonken, stof en licht op het landschap. */
    void boom(Vec3 at, double t0, double r, double power, boolean dust) {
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

    void telegraph(double until) {
        if (t < 6 || t > until) return;
        fx.zone(T, ring.radius, A, lin(6, until, t), .8 * s(6, 16, t));
    }

    /** Ringen maken zich los van de armen en vormen een kring om de uitvoerder. */
    void muster(double end) {
        if (t > end) return;
        double fade = 1 - s(end - 6, end, t);
        fx.ground(C, 3.6 * out(t / 18), Fx.SIGIL, A, 1.6 * fade);
        fx.light(chest(), 8, A, .6 * fade * s(0, 12, t));
        fx.sparks(Fx.INFLOW, A, B, chest(), 420, .035).p(4.5, 0, .018, 1).alpha(fade * s(2, 12, t));
        fx.sparks(Fx.RISE, A, B, C, 260, .035).p(2.6, 4, .012, 0).alpha(fade * s(0, 10, t));
    }

    Fx.Draw ring(Vec3 at, double radius, double glow) {
        return fx.ring(A, B, at, radius, Math.max(.035, radius * .085), glow);
    }

    // ---- gedeelde bouwstenen -------------------------------------------------------------------

    /** Drakenkop in de kleuren a en b; schub 1 = schubben in de ringkleur in plaats van vuurrood. */
    void head(Vec3 h, Vec3 d, double g, int a, int b, double scale) {
        Vec3 side = d.cross(UP).normalize(), top = side.cross(d).normalize();
        fx.draw(Fx.SPHERE, Fx.SCALES, a, b, h).p(scale, 0, 0, 0).along(d).scale(1.35 * g, 2.1 * g, 1.2 * g);
        fx.glow(a, b, h.add(d.scale(2.4 * g)), 2.6 * g, 1).alpha(.8);
        double jaw = .25 + .2 * Math.sin(t * .35);
        fx.draw(Fx.SHARD, Fx.ROCK, a, b, h.add(top.scale(.45 * g))).p(0, 3, 0, 0).along(d.add(top.scale(.05))).scale(3.6 * g, 4.2 * g, 3 * g);
        fx.draw(Fx.SHARD, Fx.ROCK, a, b, h.subtract(top.scale(.45 * g))).p(0, 3, 0, 0).along(d.subtract(top.scale(jaw))).scale(2.9 * g, 3.4 * g, 2.3 * g);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 o = h.add(side.scale(s * .6 * g)).add(top.scale(.8 * g));
            fx.draw(Fx.SHARD, Fx.ROCK, a, b, o).p(0, 2, 0, 0).along(d.scale(-1).add(top.scale(.7)).add(side.scale(s * .4))).scale(2.2 * g, 4.4 * g, 2.2 * g);
            fx.glow(b, 0xFFFFFF, h.add(d.scale(1.5 * g)).add(side.scale(s * .62 * g)).add(top.scale(.75 * g)), .55 * g, 1).alpha(2);
            List<Vec3> w = new ArrayList<>();
            for (int i = 0; i < 12; i++) w.add(h.add(d.scale(2.6 * g - i * .75)).add(side.scale(s * (.5 + i * .22))).add(top.scale(Math.sin(t * .4 - i * .6) * .4 + .2)));
            fx.ribbon(a, b, w, .14, .02);
        }
        for (int i = 0; i < 14; i++) {
            double q0 = i * TAU / 14;
            Vec3 o = side.scale(Math.cos(q0)).add(top.scale(Math.sin(q0) * .9 + .2)), q = h.subtract(d.scale(1.1 * g)).add(o.scale(1.1 * g));
            List<Vec3> w = List.of(q, q.subtract(d.scale(1.6 * g)).add(o.scale(.9 * g)), q.subtract(d.scale((3.4 + .7 * Math.sin(t * .5 + i * 2)) * g)).add(o.scale((1 + .3 * Math.sin(t * .4 + i)) * g)));
            fx.ribbon(a, b, w, .55 * g, .03).alpha(.7);
        }
    }

    interface Path { Vec3 at(double q); }

    /** Kronkelend lichaam dat een pad volgt: kop op tijdstip t, staart erachteraan. Alleen zichtbaar tussen from en to. */
    void serpent(Path path, double from, double to, int n, double width, double grow, int a, int b, double scale) {
        if (t <= from || grow <= 0) return;
        for (int i = n - 1; i >= 1; i--) {
            double q = t - i * .62;
            if (q < from || q > to + 1) continue;
            Vec3 p = path.at(q), d = path.at(q + .5).subtract(p);
            double w = width * Math.sin(Math.min(1, (n - i) / (n * .75)) * Math.PI / 2) * grow + .1;
            fx.draw(Fx.SPHERE, Fx.SCALES, a, b, p).p(scale, 0, 0, 0).seed(i).along(d).scale(w, w * 1.7, w);
            if (i % 3 == 0) fx.glow(a, b, p, w * 2.6, 0).alpha(.22);
            if (i % 2 == 0) {
                Vec3 dir = d.normalize(), fin = dir.cross(dir.cross(UP)).scale(-1).normalize();
                fx.draw(Fx.SHARD, Fx.ROCK, a, b, p.add(fin.scale(w * .55))).p(0, 2.2, 0, 0).along(fin.subtract(dir.scale(.9))).scale(w * 1.1, w * 1.9, w * 1.1);
            }
        }
        if (t < to) {
            Vec3 h = path.at(t);
            head(h, path.at(t + .6).subtract(path.at(t - .2)).normalize(), grow * width / 1.25, a, b, scale);
            fx.light(h, 24, a, 2.6 * grow);
        }
    }

    /** Waaier van sikkelvormige sneden rond een punt. */
    void slashes(Vec3 at, double t0, int n, double size, int a, int b) {
        double d = t - t0;
        if (d < -1 || d > 13) return;
        Random r = new Random((long) (t0 * 97) + seed);
        for (int i = 0; i < n; i++) {
            double q = lin(i * .35, 7 + i * .5, d + 1);
            fx.draw(Fx.ARC, Fx.CUT, a, b, at).pr(q * 1.35).ry(r.nextDouble() * TAU).rx((r.nextDouble() - .5) * 2.4).rz((r.nextDouble() - .5) * 2).scale(size * (.7 + .5 * r.nextDouble()) * (1 + .15 * q)).alpha(1.7 * (1 - s(.55, 1, q)));
        }
    }

    /** Delen van de vuist: x dwars, y omhoog, z vooruit en de halve afmetingen. De knokkels wijzen omlaag. */
    static final double[][] FIST = fist();

    static double[][] fist() {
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

    static double z(int i) {
        return Mth.frac(Math.sin(i * 12.9898) * 43758.5453);
    }

    /** Vleugels van licht: veren als linten, aan beide kanten van at. back wijst naar achteren, side naar rechts. */
    void wings(Vec3 at, Vec3 back, Vec3 side, double span, double open, double flap, int a, int b, double alpha) {
        wings(fx, at, back, side, span, open, flap, a, b, alpha);
    }

    static void wings(Fx fx, Vec3 at, Vec3 back, Vec3 side, double span, double open, double flap, int a, int b, double alpha) {
        if (alpha <= .01 || open <= .01) return;
        for (int s = -1; s <= 1; s += 2) {
            List<Vec3> arm = new ArrayList<>();
            for (int i = 0; i <= 10; i++) arm.add(arm(at, back, side.scale(s), span, open, flap, i / 10.0));
            fx.ribbon(a, b, arm, span * .030, span * .014).alpha(alpha * .8);
            // Slagpennen hangen van de arm: bij het lijf omlaag, aan de punt naar buiten.
            for (int row = 0; row < 2; row++) for (int i = 0, n = row == 0 ? 12 : 9; i < n; i++) {
                double k = (i + .4 * row) / (n - 1.0), ang = Math.toRadians(mix(-100, mix(-62, 24, open), Math.pow(k, 1.25)) + flap * 12 * k);
                double len = span * (row == 0 ? .34 + .32 * k * open : .17 + .13 * k * open);
                Vec3 dir = side.scale(s * Math.cos(ang)).add(0, Math.sin(ang), 0), root = arm(at, back, side.scale(s), span, open, flap, .06 + .94 * Math.min(1, k));
                List<Vec3> pts = new ArrayList<>();
                for (int j = 0; j <= 5; j++) {
                    double q = j / 5.0;
                    pts.add(root.add(dir.scale(len * q)).add(back.scale(len * (.05 + .18 * q * q))).add(0, -len * .13 * q * q, 0));
                }
                fx.ribbon(a, b, pts, span * (row == 0 ? .050 : .036), span * .008).alpha(alpha * (row == 0 ? .5 : .4));
            }
        }
    }

    private static Vec3 arm(Vec3 at, Vec3 back, Vec3 out, double span, double open, double flap, double q) {
        return at.add(out.scale(span * .62 * q * (.3 + .7 * open))).add(0, span * (.42 * Math.sin(q * 2.2) * (.4 + .6 * open) + .13 * flap * q), 0).add(back.scale(span * (.03 + .12 * q)));
    }

    /** Kleur van ring i, rondlopend. */
    static RingType tone(int i) {
        return RingType.ALL[Math.floorMod(i, 10)];
    }

    /** Twee elementen cirkelen om elkaar en smelten samen voor de borst; op tijdstip end. */
    void fuse(double end) {
        RingType l = ring.left, r = ring.right;
        Vec3 heart = chest().add(F.scale(1.5)).add(0, .35, 0);
        double k = in(lin(8, end, t));
        if (t < end) {
            for (int s = 0; s < 2; s++) {
                RingType e = s == 0 ? l : r;
                double a = s * Math.PI + t * .11 + k * 9, rad = 2.9 * (1 - k) * s(0, 12, t) + .05;
                Vec3 p = heart.add(R.scale(Math.cos(a) * rad)).add(0, Math.sin(a) * rad * .55, 0).add(F.scale(Math.sin(a) * rad * .5));
                for (int i = 0; i < 5; i++) fx.ring(e.colorA, e.colorB, p, (.34 + i * .1) * (1 - .55 * k), .035, 1.8 + 2 * k).ry(i * 1.1 + t * .09).rx(t * (.06 + .02 * i) + i).alpha(s(0, 8, t));
                fx.glow(e.colorA, e.colorB, p, 1.5 + k, 2).alpha(.9 * s(2, 10, t));
                fx.sparks(Fx.INFLOW, e.colorA, e.colorB, p, 420, .03).p(2.6, 0, .03, 1).seed(s).alpha(s(4, 14, t));
                fx.light(p, 11, e.colorA, 1.6 * s(0, 12, t));
                List<Vec3> trail = new ArrayList<>();
                for (int j = 0; j < 12; j++) {
                    double b = a - j * .17, q = rad * (1 + j * .02);
                    trail.add(heart.add(R.scale(Math.cos(b) * q)).add(0, Math.sin(b) * q * .55, 0).add(F.scale(Math.sin(b) * q * .5)));
                }
                fx.ribbon(e.colorA, e.colorB, trail, .16, .01).alpha(1.1 * s(6, 14, t));
            }
            fx.ground(C, 4.2 * out(t / 18), Fx.SIGIL, A, 1.7);
        } else {
            double d = t - end, f = Math.exp(-d * .16);
            fx.flash(B, .55 * Math.exp(-d * .45) * away(C));
            fx.draw(Fx.SPHERE, Fx.SHIELD, A, B, heart).scale(7 * out(d / 16)).alpha(1.2 * f);
            fx.sparks(Fx.BURST, l.colorA, l.colorB, heart, 1100, .05).p(8, 2, 0, 0).pr(d / 26);
            fx.sparks(Fx.BURST, r.colorA, r.colorB, heart, 1100, .05).p(6, 4, 0, 0).pr(d / 26).seed(5);
            fx.wave(C, 20 * out(d / 22), 1, A, 2.4 * f);
            fx.light(heart, 20, A, 2.6 * f);
            shake(1.1 * f, C);
        }
    }

    abstract void draw(int scene);

    /** Kiest en tekent de juiste scène. */
    static void play(Fx fx, Casts.Active c, float t, Vec3 caster, double tall, boolean own) {
        int scene = c.msg.scene();
        if (scene < 10) {
            new Scenes(fx, c, t, caster, tall, own).draw(scene);
            if (c.msg.level() >= nl.ascension.Levels.MAX) new Mastery(fx, c, t, caster, tall, own).draw(scene);
        } else if (scene < Net.ABSORB) {
            new Combos(fx, c, t, caster, tall, own).draw(scene);
        } else {
            new Rites(fx, c, t, caster, tall, own).draw(scene);
        }
    }
}
