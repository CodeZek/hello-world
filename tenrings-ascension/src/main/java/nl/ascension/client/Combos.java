package nl.ascension.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.world.phys.Vec3;
import nl.ascension.RingType;

/** De vijf fusies van twee ringen, en het oordeel van de Eerste Drager. */
final class Combos extends Stage {
    Combos(Fx fx, Casts.Active c, float t, Vec3 caster, double tall, boolean own) {
        super(fx, c, t, caster, tall, own);
    }

    @Override
    void draw(int scene) {
        switch (ring) {
            case DELUGE -> deluge();
            case FIRESTORM -> firestorm();
            case GLACIER -> glacier();
            case ECLIPSE -> eclipse();
            case ENDTIME -> endtime();
            case FIRST -> judgement();
            default -> { }
        }
    }

    /** Ring i van de tien, om en om in de kleur van de twee elementen. */
    private RingType half(int i) {
        return i % 2 == 0 ? ring.left : ring.right;
    }

    private Fx.Draw half(int i, Vec3 at, double radius, double glow) {
        RingType e = half(i);
        return fx.ring(e.colorA, e.colorB, at, radius, Math.max(.035, radius * .07), glow);
    }

    private void clouds(Vec3 at, double wide, double alpha, int a, int b) {
        Random r = new Random(5);
        for (int i = 0; i < 40; i++) {
            double q = r.nextDouble() * TAU + t * .014 * (1 + r.nextDouble()), d = 3 + r.nextDouble() * wide;
            double lit = Math.pow(Math.max(0, Math.sin(t * .9 + i * 2.4)), 12);
            fx.smoke(lit > .4 ? a : 0x10141D, lit > .4 ? b : 0x4A566B, at.add(Math.cos(q) * d, r.nextDouble() * 4 - d * .12, Math.sin(q) * d), 7 + r.nextDouble() * 4, i).alpha(alpha * .95);
        }
    }

    private void wall(Vec3 centre, double a, double radius, double high, double wide, double curl, boolean inward, int seed, double alpha) {
        Vec3 at = centre.add(polar(a, radius)).add(0, -.8, 0), d = centre.subtract(at).multiply(inward ? 1 : -1, 0, inward ? 1 : -1);
        fx.draw(Fx.WAVE, Fx.WATER, 0x1FA8E0, 0xD8FFFA, at).p(curl, 0, 0, 0).seed(seed).ry(Math.atan2(d.x, d.z)).scale(wide, high, high * .9).alpha(alpha);
    }

    // ---- Storm + Getij: Onweersvloed ----------------------------------------------------------

    private Vec3 leviathan(double q) {
        double k = lin(98, 138, q), a = (q - 98) * .17;
        if (q <= 138) return up(T, 1 + 30 * Math.pow(k, .85)).add(polar(a, 6 + 5 * Math.sin(k * Math.PI * .8)));
        Vec3 p0 = leviathan(138), p1 = p0.add(p0.subtract(leviathan(137.5)).scale(9)), p2 = up(T, 34), p3 = up(T, .5);
        double j = lin(138, 150, q), i = 1 - j;
        return p0.scale(i * i * i).add(p1.scale(3 * i * i * j)).add(p2.scale(3 * i * j * j)).add(p3.scale(j * j * j));
    }

    private void deluge() {
        fuse(40);
        telegraph(96);
        fx.dark = (float) (.66 * env(30, 62, 150, 174));
        fx.tintColor = 0x86C8F0;
        fx.tint = (float) (.35 * env(40, 64, 150, 174));
        double cloud = env(34, 62, 152, 172);
        clouds(up(T, 38), 22, cloud, 0x59D9FF, 0xE8FBFF);
        fx.light(up(T, 30), 50, 0x59D9FF, 1.1 * cloud * (.6 + .4 * Math.sin(t * 1.7)));
        // Rondom het doelwit rijst een muur van water op die zich sluit.
        double close = Math.pow(lin(52, 97, t), 2.2), rad = mix(27, 4.5, close), rise = s(44, 74, t), fall = s(96, 105, t);
        double high = mix(9, 18, close) * rise * (1 - fall);
        if (rise > 0 && fall < 1) {
            for (int i = 0; i < 12; i++) {
                double a = i * TAU / 12 + close * .8;
                wall(T, a, rad, high * (.9 + .2 * z(i)), rad * .36 + 1.2, mix(.12, .6, close), true, i, .97 * (1 - fall));
                Vec3 crest = T.add(polar(a, rad - high * .4)).add(0, high * .92, 0);
                fx.sparks(Fx.BURST, 0xB8FFF4, 0xFFFFFF, crest, 130, .075).p(5, 5, 0, 0).pr((t * .045 + i * .23) % 1).seed(i).alpha(rise);
                if (i % 2 == 0) fx.smoke(0xA9DCEB, 0xFFFFFF, T.add(polar(a + .2, rad - 2)).add(0, 1, 0), 3, i).alpha(.5 * rise);
                if (t > 62 && (int) (t / 4 + i * 5) % 11 == 0) fx.bolt(0x59D9FF, 0xE8FBFF, up(T, 37).add(polar(a, 9)), crest, .16, .2, i + seed, 1);
            }
            fx.ground(T, 26 * rise, Fx.RIME, 0x1FA8E0, .8 * rise * (1 - fall));
            fx.light(up(T, 5), 30, 0x1FA8E0, 1.5 * rise);
            shake(.5 * rise * close, T);
        }
        for (int i = 0; i < 10; i++) {
            double k = s(42 + i, 66 + i, t), a = i * TAU / 10 + t * .16;
            Vec3 at = chest().add(F.scale(1.5)).add(polar(a, .8)).lerp(up(T, 15 + i * 2.2), k).add(0, Math.sin(k * Math.PI) * 5, 0);
            if (t > 40) half(i, at, mix(.4, 3.4 + (i % 3) * .8, k), 1.6 + k).ry(t * .1 * (i % 2 == 0 ? 1 : -1)).rx(Math.sin(t * .06 + i) * .14).alpha(1 - s(150, 160, t));
        }
        for (int i = 0; i < 6; i++) boom(T, ring.impacts[i], i == 0 ? 15 : i == 5 ? 18 : 9, i == 0 ? 1 : i == 5 ? 1.4 : .4, false);
        double g = env(96, 102, 150, 166), e = out(lin(96, 110, t));
        if (g > 0) {
            for (int i = 0; i < 3; i++) fx.draw(Fx.TUBE, Fx.ENERGY, 0x1FA8E0, 0xB8FFF4, T).p(1.5 + i * .4, 5, .2, 0).scale(1.5 + i * 1.3, (34 - i * 7) * e, 1.5 + i * 1.3).alpha(g * (i == 0 ? .55 : .22));
            fx.sparks(Fx.STREAM, 0x1FA8E0, 0xFFFFFF, T, 2200, .1).p(4, 32, .05, 9).alpha(g);
            fx.sparks(Fx.TWISTER, A, B, T, 1800, .09).p(10, 26, .02, 3).alpha(g);
            for (int i = 0; i < 5; i++) { // bliksem kruipt langs de waterzuil omhoog
                double a = i * TAU / 5 + Math.floor(t / 4) * 1.1;
                fx.bolt(0x59D9FF, 0xFFFFFF, T.add(polar(a, 3)), up(T, 30 * e).add(polar(a + 2.2, 4)), .13, .16, i * 7L, g);
                fx.bolt(0x59D9FF, 0xFFFFFF, up(T, .4).add(polar(a, 2)), up(T, .3).add(polar(a + .5, 14)), .09, .26, i * 3L, g);
            }
            fx.light(up(T, 8), 36, A, 2 * g);
            fx.ground(T, 20 * e, Fx.CRACKS, 0x59D9FF, 1.9 * g);
        }
        serpent(this::leviathan, 98, 150, 54, 1.75, s(98, 108, t), 0x1FA8E0, 0xB8FFF4, 1);
        for (int n = 1; n < 6; n++) {
            double f = t < ring.impacts[n] ? 0 : Math.exp(-(t - ring.impacts[n]) * .2);
            for (int i = 0; i < 4 && f > .03; i++) {
                Vec3 to = T.add(polar(i * TAU / 4 + n, 5 + 3 * z(i + n)));
                fx.bolt(0x59D9FF, 0xFFFFFF, up(T, 37).add(polar(i + n, 7)), to, n == 5 ? .5 : .3, .16, n * 10L + i, f);
                fx.light(up(to, 1), 10, 0xE8FBFF, 1.6 * f);
            }
        }
        fx.sparks(Fx.RAIN, 0x9CD4FF, 0xFFFFFF, T, 2000, .045).p(24, 30, .05, 0).alpha(env(50, 70, 156, 174));
        if (t > 150) {
            double k = lin(150, 172, t), f = 1 - s(.3, 1, k);
            fx.draw(Fx.TUBE, Fx.ENERGY, 0x59D9FF, 0xFFFFFF, T).p(1.1, 6, .3, 0).scale(3.4 * f + .1, 44, 3.4 * f + .1).alpha(1.2 * f);
            for (int i = 0; i < 12; i++) wall(T, i * TAU / 12, 4 + 24 * out(k), 9 * Math.sin(Math.PI * Math.min(1, k * 1.1 + .12)), 2 + 8 * out(k), .5, false, i + 20, .95 * f);
            fx.sparks(Fx.BURST, 0xB8FFF4, 0xFFFFFF, up(T, 2), 3000, .13).p(28, 16, 0, 0).pr(k).seed(3);
        }
    }

    // ---- Vlam + Wind: Vuurtornado -------------------------------------------------------------

    private void firestorm() {
        fuse(38);
        telegraph(70);
        double life = env(40, 64, 148, 160), tight = s(134, 147, t) * (1 - s(148, 151, t));
        fx.dark = (float) (.6 * env(30, 62, 170, 182));
        fx.tintColor = 0xFF9A5A;
        fx.tint = (float) (.35 * env(44, 70, 148, 178));
        double h = 33 * out(lin(40, 74, t)), w = (1 - .78 * tight) * (1 + 1.5 * s(148, 158, t));
        if (life > 0) {
            for (int i = 0; i < 3; i++) fx.draw(Fx.TUBE, Fx.FIRESPIN, A, 0xFFA838, T).p(2.7 - i * .3, .38 + i * .06, 0, 0).seed(i * 3).ry(t * (.14 + i * .05)).scale((1.5 + i * 1.15) * w, h * (1 - i * .07), (1.5 + i * 1.15) * w).alpha(life);
            for (int i = 0; i < 2; i++) fx.draw(Fx.TUBE, Fx.WIND, 0xFFB060, 0xFFF4D0, T).p(3.1, 0, 0, 0).seed(i).ry(t * (.2 + i * .06)).scale((3.4 + i) * w, h, (3.4 + i) * w).alpha(life * .8);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.5, 5, .25, 0).scale(.8 + .8 * tight, h, .8 + .8 * tight).alpha(life * (.18 + .8 * tight));
            fx.sparks(Fx.TWISTER, A, B, T, 1700, .09).p(12 * w, h + 2, .02, 2 * w).alpha(life);
            fx.sparks(Fx.TWISTER, 0x6CF2A8, 0xF0FFF4, T, 900, .08).p(14 * w, h, .024, 4 * w).seed(3).alpha(life);
            for (int i = 0; i < 4; i++) { // vier dochterstormen
                double a = i * TAU / 4 + t * .075, e = out(lin(56 + i * 4, 76 + i * 4, t));
                Vec3 at = T.add(polar(a, 12.5 * (1 - tight) + .5));
                fx.draw(Fx.TUBE, Fx.FIRESPIN, A, 0xFFA838, at).p(2.5, .40, 0, 0).seed(i + 9).ry(-t * .25).scale(1, 14 * e, 1).alpha(life * e);
                fx.draw(Fx.TUBE, Fx.WIND, 0x6CF2A8, 0xF0FFF4, at).p(2.8, 0, 0, 0).seed(i).ry(-t * .3).scale(1.3, 14 * e, 1.3).alpha(life * e * .9);
                fx.sparks(Fx.TWISTER, A, B, at, 320, .07).p(4, 13, .03, 1).seed(i).alpha(life * e);
                if (i < 2) fx.light(up(at, 3), 13, A, 1.6 * life * e);
            }
            Random r = new Random(31);
            for (int i = 0; i < 34; i++) {
                double q = (r.nextDouble() + t * (.006 + .006 * r.nextDouble())) % 1, a = r.nextDouble() * TAU + t * (.34 - .17 * q), rr = (3 + 9 * q) * w;
                fx.draw(Fx.STONE, Fx.ROCK, A, B, up(T, q * h).add(polar(a, rr))).p(0, 2.2, 0, 0).seed(i).ry(t * .2 + i).rx(t * .15).scale(.2 + .55 * r.nextDouble()).alpha(life * (1 - s(.85, 1, q)));
            }
            fx.light(up(T, 9), 38, A, 2.2 * life * (.85 + .15 * Math.sin(t * 1.3)));
            fx.ground(T, 17 * s(50, 80, t), Fx.CRACKS, 0xFF5A14, 2 * life);
            for (int i = 0; i < 16; i++) fx.smoke(0x2A1A14, 0x8A5A3A, up(T, .9).add(polar(i * TAU / 16 + t * .09, (6.5 + i % 3 * 2) * w)), 3.1, i).alpha(.45 * life);
            shake(.45 * life, T);
        }
        for (int i = 0; i < 10; i++) {
            double k = s(40 + i * 1.5, 64 + i * 1.5, t), a = i * TAU / 10 + t * .15;
            Vec3 at = chest().add(F.scale(1.5)).add(polar(a, .7)).lerp(up(T, 1.6 + i * h * .098).add(polar(t * .11 + i * .55, .9 * k)), k).add(0, Math.sin(k * Math.PI) * 4, 0);
            if (t > 38) half(i, at, mix(.4, (2.1 + i * .95) * w, k), 1.8 + tight * 3).ry(t * .3).rx(.16 * Math.sin(t * .17 + i * .9) * k).alpha(1 - s(150, 162, t));
        }
        // Een vuurdraak en een winddraak jagen elkaar omhoog in de storm.
        for (int d = 0; d < 2; d++) {
            int side = d;
            Path path = q -> {
                double k = lin(74, 146, q);
                return up(T, 1 + 36 * k).add(polar(side * Math.PI + (q - 74) * .15, (7.5 + 2.5 * Math.sin(k * 5)) * (1 - .75 * s(134, 146, q))));
            };
            serpent(path, 74, 146, 40, 1.1, s(74, 88, t) * (1 - s(144, 149, t)), d == 0 ? 0xFF5A14 : 0x35C884, d == 0 ? 0xFFD36B : 0xE8FFF0, d);
        }
        for (int n = 0; n < 5; n++) {
            slashes(up(T, 3 + n * 2), ring.impacts[n], 7, 10, half(n).colorA, half(n).colorB);
            boom(T, ring.impacts[n], 8, .4, n == 0);
        }
        fx.sparks(Fx.INFLOW, A, B, up(T, 10), 2000, .1).p(20, 0, .05, 1).alpha(env(132, 138, 144, 148));
        boom(T, 148, 17, 1.4, true);
        if (t > 148) {
            double d = lin(148, 182, t), e = out(lin(148, 162, t)), f = 1 - s(.55, 1, d);
            fx.draw(Fx.SPHERE, Fx.FIRE, A, B, up(T, 3 * e)).p(.0, -.2, 0, 0).scale(11 * e).pr(d * 1.5).alpha(.9);
            fx.sparks(Fx.BURST, A, B, up(T, 4), 3000, .13).p(28, 8, 0, 0).pr(lin(148, 178, t)).seed(4);
            fx.sparks(Fx.RISE, A, B, T, 1600, .09).p(16, 24, .014, 0).alpha(f);
            for (int i = 0; i < 4; i++) fx.draw(Fx.DISC, Fx.SHOCK, A, B, up(T, 1 + i * 4)).pr(out(d * 1.5)).scale(22 - i * 3).alpha(1.1);
            phoenix(up(T, 5 + 20 * out(lin(150, 184, t))), s(149, 162, t), 1 - s(174, 182, t));
        }
    }

    /** Uit de explosie stijgt een feniks op, met de borst naar voren. */
    private void phoenix(Vec3 at, double open, double alpha) {
        if (alpha <= 0) return;
        double flap = Math.sin(t * .30), g = open;
        Vec3 lean = F.scale(.35).add(0, 1, 0).normalize(), neck = at.add(lean.scale(3.6 * g)), head = neck.add(F.scale(1.1 * g)).add(0, .9 * g, 0);
        wings(at.add(0, 1.4 * g, 0), F.scale(-1), R, 27, open, flap, 0xFF3A08, 0xFF9A2A, 1.25 * alpha);
        wings(at.add(0, 1.0 * g, 0).subtract(F.scale(.6)), F.scale(-1), R, 18, open, flap * .8, 0xFF7A14, 0xFFD068, .8 * alpha);
        fx.draw(Fx.SPHERE, Fx.FIRE, 0xFF7A14, 0xFFD068, at).p(.4, .05, 0, 0).along(lean).scale(1.35 * g, 3.3 * g, 1.35 * g).alpha(.9 * alpha);
        fx.ribbon(0xFF7A14, 0xFFE0A0, List.of(at.add(lean.scale(1.5 * g)), neck.subtract(F.scale(.5 * g)), neck.add(0, .5 * g, 0), head), 1.0 * g, .55 * g).alpha(.7 * alpha);
        fx.draw(Fx.SPHERE, Fx.FIRE, 0xFF9A2A, 0xFFE0A0, head).p(.6, -.05, 0, 0).scale(.85 * g).alpha(.9 * alpha);
        fx.draw(Fx.SHARD, Fx.METAL, 0xFFB040, 0xFFF0C0, head.add(F.scale(.5 * g))).p(1, 2, 0, 0).along(F.add(0, -.25, 0)).scale(2.2 * g, 2.0 * g, 2.2 * g).alpha(alpha);
        for (int s = -1; s <= 1; s += 2) fx.glow(0xFFFFFF, 0xFFFFFF, head.add(F.scale(.6 * g)).add(R.scale(s * .42 * g)).add(0, .25 * g, 0), .7 * g, 1).alpha(1.5 * alpha);
        for (int i = 0; i < 5; i++) { // kuif
            Vec3 d = F.scale(-.6 - i * .22).add(0, 1, 0).normalize();
            fx.ribbon(0xFF5A14, 0xFFC25A, List.of(head, head.add(d.scale(1.6 * g)), head.add(d.scale(3.2 * g)).add(0, Math.sin(t * .3 + i) * .3 - .5, 0)), .24, .03).alpha(.9 * alpha);
        }
        for (int i = 0; i < 9; i++) { // staartveren
            double x = (i - 4) * .55;
            List<Vec3> w = new ArrayList<>();
            for (int j = 0; j <= 9; j++) w.add(at.add(0, -1.5 * g - j * 1.45 * g, 0).add(R.scale(x * (.3 + j * .30) + Math.sin(t * .2 - j * .5 + i) * .07 * j)).add(F.scale(-.06 * j * j)));
            fx.ribbon(0xFF4A0C, 0xFFB040, w, .75, .10).alpha(.75 * alpha);
            fx.glow(0xFF7A14, 0xFFE0A0, w.get(9), 1.6 * g, 1).alpha(.9 * alpha);
        }
        fx.glow(0xFF4A0C, 0xFF9A2A, at, 13 * g, 0).alpha(.35 * alpha);
        fx.light(at, 46, A, 2.6 * alpha);
    }

    // ---- Vorst + Berg: Hemelgletsjer ----------------------------------------------------------

    private void glacier() {
        fuse(38);
        telegraph(102);
        double cold = env(40, 66, 142, 166), burst = t - 142, fall = in(lin(88, 102, t));
        fx.tintColor = 0xA8CCFF;
        fx.tint = (float) (.4 * cold);
        fx.dark = (float) (.45 * cold);
        fx.vignette = (float) (.35 * cold);
        fx.desat = (float) (.55 * env(132, 138, 142, 143));
        double base = mix(24 + 2.5 * s(74, 88, t) + Math.sin(t * .08) * .4, -1.2, fall), turn = (t < 102 ? t : 102) * .008;
        fx.ground(T, 20 * s(46, 80, t), Fx.RIME, 0x8FD8FF, 1.2 * cold);
        shake(.35 * env(44, 60, 86, 90), T);
        // Zwevende berg: rotsplateau, ijspieken erbovenop en een krans van ijspegels eronder.
        Random r = new Random(23);
        for (int i = 0; i < 78; i++) {
            double a = r.nextDouble() * TAU, x = r.nextDouble(), w = r.nextDouble(), late = r.nextDouble(), b = a + turn;
            double k = s(40 + late * 22, 62 + late * 20, t);
            if (k <= 0) continue;
            Vec3 home, dir;
            double size;
            boolean ice = i >= 20;
            if (i < 20) { // rotsplateau
                home = polar(b, 7.4 * Math.sqrt(x)).add(0, 9 + 2.4 * w - x * 1.2, 0);
                dir = UP;
                size = 2.4 + 1.5 * w;
            } else if (i < 50) { // pegels omlaag, de langste in het midden
                double rr = 7.6 * Math.sqrt(x);
                home = polar(b, rr).add(0, 9.6, 0);
                dir = polar(b, .12 + rr * .03).add(0, -1, 0);
                size = (13 - rr * 1.15) * (.72 + .35 * w);
            } else { // pieken omhoog
                double rr = 7.4 * Math.sqrt(x);
                home = polar(b, rr).add(0, 9.4, 0);
                dir = polar(b, .05 + rr * .07).add(0, 1, 0);
                size = (14 - rr * 1.25) * (.6 + .4 * w);
            }
            Vec3 from = T.add(polar(a, 6 + 13 * x)).add(0, -2, 0), at = from.lerp(up(T, base).add(home), k).add(polar(a + k * 3, Math.sin(k * Math.PI) * 5));
            double gone = 1;
            if (burst > 0) { // alles spat uiteen
                Vec3 out = home.add(0, -5, 0).normalize();
                at = at.add(out.scale(burst * (.55 + .5 * w))).add(0, burst * .32 - burst * burst * .021, 0);
                gone = 1 - s(12, 29, burst);
            }
            double spin = (1 - k) * (a * 3 + t * .05) + Math.max(0, burst) * .14 * (w - .3);
            if (ice) fx.draw(Fx.SHARD, Fx.ICE, 0x8FD8FF, 0xFFFFFF, at).seed(i).ry(spin).rx(spin * .7).along(dir).scale(size * .9 * gone, size * (.25 + .75 * k) * gone, size * .9 * gone);
            else fx.draw(Fx.STONE, Fx.ROCK, 0x8FD8FF, 0xFFE0A0, at).p(.7, .25 + 1.6 * s(112, 140, t), 0, 0).seed(i).ry(spin + a).rx(spin).scale(size * gone * (.4 + .6 * k), size * .75 * gone * (.4 + .6 * k), size * gone * (.4 + .6 * k));
        }
        fx.light(up(T, base + 6), 34, 0x8FD8FF, 1.9 * env(56, 76, 138, 146));
        for (int i = 0; i < 14 && burst < 0; i++) fx.smoke(0xA8C8E0, 0xFFFFFF, up(T, base + 8 + z(i) * 3).add(polar(i * TAU / 14 + t * .01, 8 + 3 * z(i + 3))), 3.4, i).alpha(.4 * env(56, 76, 130, 142));
        // De ringen vormen een poort waar de berg doorheen valt.
        for (int i = 0; i < 10; i++) {
            double k = s(44 + i * 2, 70 + i * 1.5, t), a = i * TAU / 10 + t * .12;
            Vec3 at = chest().add(F.scale(1.5)).add(polar(a, .8)).lerp(up(T, 2 + i * 2.1), k).add(0, Math.sin(k * Math.PI) * 4, 0);
            double hit = t < 102 ? 0 : Math.exp(-(t - 102) * .15);
            if (t > 38) half(i, at, mix(.4, 9 + (i % 2) * .8 - i * .12, k) * (1 + .3 * hit), 1.5 + k + 2 * hit).ry(t * .05 * (i % 2 == 0 ? 1 : -1)).alpha(1 - s(104, 122, t));
        }
        if (fall > 0 && t < 102) for (int i = 0; i < 12; i++) {
            Vec3 b = T.add(polar(i * TAU / 12, 7.5)).add(0, base + 6, 0);
            fx.ribbon(0xBFE6FF, 0xFFFFFF, List.of(b, up(b, 10), up(b, 22)), .2, .01).alpha(fall * 1.5);
        }
        boom(T, 102, 18, 1.3, true);
        boom(T, 112, 15, .55, true);
        // Drie kringen van ijs en rots breken uit de grond.
        for (int c = 0; c < 3; c++) for (int i = 0, n = 12 + c * 6; i < n; i++) {
            double born = 102 + c * 5 + z(i + c * 31) * 2.5, g = out(lin(born, born + 5, t));
            if (g <= 0) continue;
            double a = (i + z(i * 3 + c) * .6) * TAU / n, size = (8 - c * 1.5) * (.7 + .5 * z(i + 7 * c)), gone = burst > 0 ? 1 - s(0, 12, burst) : 1;
            Vec3 dir = polar(a, .62).add(0, 1, 0), at = T.add(polar(a, 8.5 + c * 4)).add(0, -.5, 0);
            boolean ice = (i + c) % 3 != 0;
            fx.draw(Fx.SHARD, ice ? Fx.ICE : Fx.ROCK, ice ? 0x8FD8FF : 0xC98A3C, ice ? 0xFFFFFF : 0xFFE0A0, at).p(0, ice ? 0 : 1.3, 0, 0).seed(i).along(dir).scale(size * .75, size * g * gone, size * .75);
        }
        fx.ground(T, 24 * out(lin(102, 116, t)), Fx.CRACKS, 0xFFC36A, 2 * env(102, 105, 146, 168));
        // Licht breekt van binnenuit door de berg.
        double swell = s(112, 141, t) * (burst < 0 ? 1 : 0);
        Vec3 heart = up(T, 7);
        for (int i = 0; i < 18 && swell > 0; i++) {
            double k = s(112 + i * 1.3, 120 + i * 1.3, t);
            Vec3 d = new Vec3(r.nextDouble() - .5, r.nextDouble() * .8 - .1, r.nextDouble() - .5).normalize();
            fx.ribbon(i % 2 == 0 ? 0x8FD8FF : 0xFFC36A, 0xFFFFFF, List.of(heart.add(d.scale(3)), heart.add(d.scale(3 + 7 * k)), heart.add(d.scale(3 + 17 * k))), .14, .8).alpha(.55 * k);
        }
        fx.glow(0x8FD8FF, 0xFFFFFF, heart, 9 * swell, 2).alpha(.8 * swell);
        fx.sparks(Fx.INFLOW, 0x8FD8FF, 0xFFE0A0, heart, 1800, .08).p(20, 0, .035, 1).alpha(swell);
        boom(heart, 142, 20, 1.5, false);
        boom(T, 143, 18, .7, true);
        if (burst > 0) {
            double d = burst / 30;
            fx.sparks(Fx.BURST, 0xFFFFFF, 0x8FD8FF, heart, 3000, .13).p(32, 9, 0, 0).pr(d).seed(8);
            fx.sparks(Fx.BURST, 0xFFC36A, 0xFFFFFF, heart, 1600, .10).p(24, 14, 0, 0).pr(d).seed(2);
            fx.draw(Fx.SPHERE, Fx.SHIELD, 0x8FD8FF, 0xFFFFFF, heart).scale(26 * out(d * 1.6)).alpha(.5 * (1 - s(.2, .8, d)));
        }
        fx.sparks(Fx.RAIN, 0xCFEAFF, 0xFFFFFF, up(T, -1), 1800, .05).p(24, 26, .007, 0).alpha(env(46, 66, 152, 170));
    }

    // ---- Zon + Schaduw: Totale Eclips ---------------------------------------------------------

    private void eclipse() {
        fuse(38);
        telegraph(98);
        Vec3 O = up(T, 27), heart = chest().add(F.scale(1.5)).add(0, .35, 0);
        double rise = s(40, 66, t), cover = s(58, 92, t), total = env(86, 95, 150, 154), end = t - 154;
        fx.dark = (float) (.3 * env(36, 56, 150, 156) + .58 * total);
        fx.desat = (float) (.45 * total);
        fx.vignette = (float) (.4 * total);
        fx.tintColor = 0xFFC070;
        fx.tint = (float) (.45 * (t < 154 ? env(40, 60, 84, 94) : 1 - s(160, 186, t)));
        double size = mix(.3, 5.8, rise);
        Vec3 sun = heart.lerp(O, rise).add(0, Math.sin(rise * Math.PI) * 4, 0);
        if (t > 38 && end < 0) {
            fx.draw(Fx.SPHERE, Fx.FIRE, 0xFFB321, 0xFFF6D0, sun).p(.35, -.5, 0, 0).scale(size).alpha(1.4);
            fx.glow(0xFFB321, 0xFFFFFF, sun, size * 3.4, 2).alpha(.9 * (1 - .8 * cover));
            fx.light(sun, 52, 0xFFB321, 2.4 * rise * (1 - .75 * total));
            // De maan schuift voor de zon en slokt haar op.
            Vec3 moon = O.add(R.scale(26 * (1 - cover))).add(F.scale(8 * (1 - cover))).add(0, -4 * (1 - cover), 0);
            double crack = s(134, 152, t);
            fx.draw(Fx.SPHERE, Fx.VOID, 0x6A35D0, 0xC9A2FF, moon).scale(6.15 * s(50, 60, t) * (1 + .03 * Math.sin(t * 1.9) * crack));
            fx.glow(0xFFB63A, 0xFFF6E0, O, 21.5 * (1 + .05 * Math.sin(t * .2)), 0).material(Fx.CORONA).pr(total).alpha(1.25 * total * (1 + .7 * crack));
            double diamond = Math.exp(-Math.pow((t - 91) * .33, 2));
            fx.glow(0xFFF6D0, 0xFFFFFF, O.subtract(R.scale(6.2)), 9 * diamond, 3).alpha(2 * diamond);
            Random r = new Random(17);
            for (int i = 0; i < 16 && crack > 0; i++) { // licht breekt door de maan
                Vec3 d = new Vec3(r.nextDouble() - .5, r.nextDouble() - .7, r.nextDouble() - .5).normalize();
                double k = s(134 + i * .8, 140 + i * .8, t);
                fx.ribbon(0xFFB63A, 0xFFFFFF, List.of(O.add(d.scale(5.8)), O.add(d.scale(6 + 6 * k)), O.add(d.scale(6 + 16 * k))), .10, .9).alpha(.6 * k);
            }
            fx.sparks(Fx.INFLOW, 0xFFB63A, 0xC9A2FF, O, 2600, .10).p(26, 0, .03, 1).alpha(env(128, 138, 150, 154));
        }
        // Schaduw kruipt over het veld.
        for (int i = 0; i < 22; i++) fx.smoke(0x07040D, 0x3A2460, up(T, .8).add(polar(i * TAU / 22 + t * .02, 9 + 6 * z(i))), 4, i).alpha(.85 * total);
        fx.ground(T, 20 * s(84, 100, t), Fx.CRACKS, 0x8A3DFF, 1.5 * total);
        for (int i = 0; i < 10; i++) { // de ringen draaien als planeten om de eclips, en vormen daarna een loop
            double a = i * TAU / 10 + t * .05 * (i % 2 == 0 ? 1 : -1.3), k = s(42 + i * 1.5, 72 + i * 1.5, t), line = s(132, 148, t);
            Vec3 orbit = O.add(polar(a, 11.5 + i % 2 * 2.4)).add(0, Math.sin(a * 2) * 2.5, 0), barrel = up(T, 2.2 + i * 1.9);
            Vec3 at = heart.add(polar(a, .8)).lerp(orbit, k).lerp(barrel, line);
            if (t > 38) half(i, at, mix(mix(.4, 1.5, k), 4.2 + .55 * i, line), 1.8 + 1.6 * line).ry(t * .1).rx((1 - line) * (1 + i)).alpha(1 - s(154, 166, t));
        }
        for (int n = 0; n < 6; n++) { // om en om lansen van zonlicht en schaduw
            int hit = ring.impacts[n];
            double d = t - hit, f = d < -3 ? 0 : d < 0 ? .5 : Math.exp(-d * .2), head = out(lin(-3, 0, d));
            RingType e = half(n);
            for (int i = 0; i < 4 && f > .03; i++) {
                Vec3 to = T.add(polar(i * TAU / 4 + n * .7, 3.5 + 6 * z(i + n * 4))), from = O.add(polar(i * TAU / 4 + n * .7, 6)), dir = to.subtract(from);
                fx.draw(Fx.TUBE, Fx.ENERGY, e.colorA, e.colorB, from).along(dir).p(.55, 5, .3, 0).scale(.95 * f + .05, dir.length() * head, .95 * f + .05).alpha(1.7 * f);
                if (d >= 0) fx.sparks(Fx.BURST, e.colorA, e.colorB, to, 260, .08).p(8, 5, 0, 0).pr(Math.min(1, d / 26)).seed(i + n);
                if (i < 1) fx.light(up(to, 1), 14, e.colorA, 2 * f);
            }
            slashes(up(T, 2.5), hit, 5, 10, e.colorA, e.colorB);
            boom(T, hit, 9, .38, n == 0);
        }
        boom(T, 154, 20, 1.5, true);
        if (end >= 0) {
            double d = end / 32, e = out(d * 2.5), f = 1 - s(.3, 1, d);
            fx.draw(Fx.TUBE, Fx.ENERGY, 0x8A3DFF, 0xFF9AD0, T).p(1.1, 6, .3, 0).scale(8.5 * f + .1, 60, 8.5 * f + .1).alpha(.9 * f);
            fx.draw(Fx.TUBE, Fx.ENERGY, 0xFFB321, 0xFFFFFF, T).p(1, 4, .4, 0).scale(5 * f + .1, 60, 5 * f + .1).alpha(1.8 * f);
            fx.draw(Fx.SPHERE, Fx.FIRE, 0xFFB321, 0xFFF6D0, O).p(-.4, -.25, 0, 0).scale(6 + 12 * e).pr(d * 1.1).alpha(1.3);
            for (int i = 0; i < 2; i++) fx.draw(Fx.DISC, Fx.SHOCK, i == 0 ? 0xFFB63A : 0x8A3DFF, 0xFFFFFF, O).rx(.25 + i * .5).pr(e * (1 - i * .2)).scale(42).alpha(1.6 * f);
            Random r = new Random(3);
            for (int i = 0; i < 26; i++) { // de maan valt in scherven
                Vec3 v = new Vec3(r.nextDouble() - .5, r.nextDouble() - .35, r.nextDouble() - .5).normalize().scale(.35 + .6 * r.nextDouble());
                fx.draw(Fx.STONE, Fx.ROCK, 0x8A3DFF, 0xFFD080, O.add(v.scale(6 + end * 1.3)).add(0, -end * end * .016, 0)).p(-.6, 1.8, 0, 0).seed(i).ry(end * .2 + i).rx(end * .13).scale((.6 + 1.5 * r.nextDouble()) * (1 - s(18, 32, end)));
            }
            fx.ground(T, 24 * e, Fx.CRACKS, 0xFFB63A, 2.2 * f);
            fx.sparks(Fx.BURST, 0xFFB63A, 0xFFFFFF, up(T, 3), 3000, .14).p(32, 6, 0, 0).pr(d).seed(1);
            fx.sparks(Fx.RAIN, 0xFFB63A, 0xC9A2FF, T, 1600, .07).p(24, 28, .012, 0).alpha(env(158, 164, 176, 186));
        }
    }

    // ---- Leegte + Eeuwigheid: Einde der Tijden ------------------------------------------------

    private void endtime() {
        fuse(40);
        telegraph(154);
        Vec3 O = up(T, 11);
        double stop = env(44, 50, 152, 155), grow = s(56, 112, t), crush = in(lin(126, 146, t)), bang = t - 154;
        fx.desat = (float) (.8 * stop);
        fx.dark = (float) (.62 * env(44, 80, 184, 204));
        fx.vignette = (float) (.35 * stop);
        if (t >= 44 && t < 70) {
            fx.wave(C, 70 * out(lin(44, 66, t)), 2.5, B, 2.5 * (1 - lin(44, 66, t)));
            fx.draw(Fx.SPHERE, Fx.SHIELD, A, B, chest()).scale(36 * out(lin(44, 64, t))).alpha(1.1 * (1 - lin(48, 64, t)));
        }
        // Een wijzerplaat zo groot als het slagveld; de tijd loopt steeds sneller terug.
        double plate = env(48, 74, 184, 204), rush = Math.pow(Math.max(0, t - 62), 2) * .0019, shrink = 1;
        fx.draw(Fx.DISC, Fx.RUNE, A, B, up(T, .35)).pr(s(46, 78, t)).ry(-rush * .25).scale(18.5 * shrink).alpha(1.3 * plate);
        fx.draw(Fx.DISC, Fx.RUNE, ring.right.colorA, B, up(T, .5)).pr(s(52, 84, t)).ry(rush * .5).scale(11).alpha(1.0 * plate).seed(4);
        for (int i = 0; i < 12; i++) {
            double a = i * TAU / 12, e = out(lin(58 + i * 1.5, 68 + i * 1.5, t)), fly = Math.max(0, t - 156 - z(i) * 8);
            Vec3 at = T.add(polar(a, 18.5 + fly * .9)).add(0, -.5 + fly * .7 - fly * fly * .022, 0);
            fx.draw(Fx.SHARD, Fx.METAL, ring.right.colorA, B, at).p(0, 1.4 + grow, 0, 0).rx(fly * .12 * z(i + 3)).rz(fly * .1).scale(7, (i % 3 == 0 ? 10 : 6.5) * e, 7).alpha(1 - s(18, 34, fly));
        }
        for (int h = 0; h < 2 && plate > 0 && bang < 0; h++) {
            double a = -rush * (h == 0 ? 1 : 1 / 6.0);
            Vec3 d = polar(a, 1);
            fx.draw(Fx.SHARD, Fx.METAL, ring.right.colorA, B, up(T, .8 + h * .3)).p(0, 2, 0, 0).along(d).scale(5, (h == 0 ? 17 : 11) * s(66, 80, t), 5).alpha(plate);
            for (int i = 1; i < 5; i++) fx.ribbon(ring.right.colorA, B, List.of(up(T, .8), T.add(polar(a + i * .07, h == 0 ? 15 : 10)).add(0, .8, 0)), .25, .1).alpha(.25 * plate * s(90, 110, t));
        }
        double alive = env(54, 62, 145, 147), rad = 4.1 * grow * (1 - .985 * crush) * (1 + .03 * Math.sin(t * .8));
        if (alive > 0) {
            fx.lensAt = O;
            fx.lensRadius = (float) (rad * 1.35);
            fx.lensPower = (float) (.6 * alive * grow);
            fx.draw(Fx.SPHERE, Fx.VOID, A, B, O).scale(rad);
            fx.draw(Fx.DISC, Fx.ACCRETION, 0xC22BFF, 0xFF9A4D, O).rx(.34).rz(.18).ry(t * .03).p(.26, 0, 0, 0).scale(rad * 4.4).alpha(alive * .85);
            fx.draw(Fx.DISC, Fx.ACCRETION, 0xFFC94A, 0xFFFFFF, O).rx(1.25).rz(-.4).ry(-t * .03).p(.34, 0, 0, 0).seed(3).scale(rad * 3.4).alpha(alive * .6);
            fx.draw(Fx.TORUS, Fx.ENERGY, A, B, O).p(.10, 0, 0, 0).rx(Math.PI / 2 + .12).scale(rad * 1.32).alpha(alive * .6);
            fx.sparks(Fx.INFLOW, A, B, O, 3000, .09).p(30, 0, .022, .5).alpha(alive * grow * .7);
            fx.light(O, 32, A, 1.8 * alive * grow);
            shake(.5 * grow + 1.2 * crush, T);
            fx.radial = (float) (.06 * crush * away(T));
            fx.radialAt = O;
            Random r = new Random(51);
            for (int i = 0; i < 54; i++) { // stenen en kleine ringen worden uit de tijd getrokken
                double born = 60 + r.nextDouble() * 60, life = 24 + r.nextDouble() * 14, q = lin(born, born + life, t), a = r.nextDouble() * TAU, far = 8 + r.nextDouble() * 13, w = r.nextDouble();
                if (q <= 0 || q >= 1) continue;
                Vec3 at = T.add(polar(a + q * q * 4.5, far * (1 - q * q))).add(0, -.5 + 11.5 * Math.pow(q, 1.3), 0);
                if (i % 3 == 0) fx.ring(ring.right.colorA, B, at, .8 * (1 - s(.7, 1, q)), .05, 2).rx(t * .1 + i).ry(i);
                else fx.draw(Fx.STONE, Fx.ROCK, A, B, at).p(0, .4 + 2 * q, 0, 0).seed(i).ry(t * .1 + i).rx(t * .08).scale((.3 + w * .9) * (1 - s(.7, 1, q)));
            }
        }
        for (int i = 0; i < 10; i++) {
            double a = i * TAU / 10 + t * .14, k = s(42 + i * 1.6, 70 + i * 1.6, t);
            double size = mix(.4, (9 + i * .75) * (1 - .97 * crush) * (1 + 60 * s(154, 172, t)), k);
            if (t > 40 && size < 60) fx.ring(half(i).colorA, half(i).colorB, chest().add(F.scale(1.5)).add(polar(a, .8)).lerp(O, k).add(0, Math.sin(k * Math.PI) * 4, 0), size, Math.max(.035, size * mix(.085, .026, k)), 1 + 2.4 * crush).ry(i * .63 + t * .03 * k).rx(k * (t * (.04 + .005 * i) + i * .7)).rz(k * i * .5).alpha(1 - s(154, 164, t));
        }
        // Acht tellen helemaal niets, op één vonk na.
        if (t >= 146 && t < 154) {
            fx.dark = .99F;
            fx.desat = 1;
            fx.vignette = .6F;
            double beat = .5 + .5 * Math.sin((t - 146) * 1.6);
            fx.glow(B, 0xFFFFFF, O, .8 + .7 * beat, 1.5).alpha(1.5);
        }
        boom(O, 154, 20, .8, false);
        boom(T, 156, 18, .45, true);
        boom(T, 162, 14, .22, false);
        boom(T, 170, 14, .22, false);
        if (bang >= 0) {
            double d = lin(0, 50, bang), e = out(d * 2.2), f = 1 - s(.35, 1, d);
            fx.flash(0xFFFFFF, Math.exp(-bang * .32) * away(T));
            fx.draw(Fx.SPHERE, Fx.FIRE, 0xFFC94A, 0xFFFFFF, O).p(-.3, .1, 0, 0).scale(10 * e).pr(s(0, .45, d) * .9).alpha(.8);
            for (int i = 0; i < 3; i++) fx.draw(Fx.SPHERE, Fx.SHIELD, i == 1 ? 0xFFC94A : A, i == 1 ? 0xFFC94A : A, O).scale((36 - i * 9) * e).alpha(.28 * f);
            // Een nieuw sterrenstelsel ontvouwt zich boven het veld.
            fx.draw(Fx.DISC, Fx.ACCRETION, A, B, O).rx(.34).rz(.18).ry(t * .02).p(.04, 0, 0, 0).scale(40 * e).alpha(1.5 * f);
            fx.draw(Fx.DISC, Fx.ACCRETION, 0xFFC94A, 0xFFFFFF, O).rx(.34).rz(.18).ry(t * .035).p(.02, 0, 0, 0).seed(2).scale(22 * e).alpha(1.1 * f);
            for (int i = 0; i < 2; i++) fx.draw(Fx.TUBE, Fx.ENERGY, i == 0 ? A : 0xFFC94A, 0xFFFFFF, O).rx(i * Math.PI + .3).p(2.2, 5, .3, 0).scale(1.1 * f + .05, 54 * e, 1.1 * f + .05).alpha(.8 * f);
            for (int i = 0; i < 3; i++) fx.draw(Fx.DISC, Fx.SHOCK, i == 1 ? 0xFFC94A : A, B, O).rx(.34 + i * .6).rz(.18).pr(e * (1 - i * .18)).scale(48).alpha(.8 * f);
            fx.sparks(Fx.BURST, A, B, O, 1800, .12).p(44, 2, 0, 0).pr(d).seed(6);
            fx.sparks(Fx.BURST, 0xFFC94A, 0xFFF0C0, O, 1600, .10).p(30, 6, 0, 0).pr(d).seed(9);
            fx.light(O, 50, 0xFFE9B0, 1.3 * f);
        }
        // De tijd valt terug op zijn plaats.
        double back = s(162, 180, t), drop = in(lin(170, 182, t));
        if (back > 0 && t < 196) {
            Vec3 at = up(T, mix(26, .8, drop));
            double gone = 1 - s(184, 194, t);
            fx.ring(0xFFC94A, 0xFFFFFF, at, 13 * back, .8, 2.6).ry(t * .04).alpha(gone);
            fx.draw(Fx.DISC, Fx.RUNE, 0xFFC94A, 0xFFFFFF, at).pr(s(163, 176, t)).ry(t * .03).scale(12.4).alpha(1.5 * gone);
        }
        boom(T, 182, 18, .7, true);
        if (t > 182) {
            double d = lin(182, 206, t), f = 1 - s(.3, 1, d);
            fx.draw(Fx.TUBE, Fx.ENERGY, 0xFFC94A, 0xFFFFFF, T).p(1.1, 6, .25, 0).scale(3 * f + .1, 55, 3 * f + .1).alpha(.9 * f);
            fx.ground(T, 24 * out(d * 3), Fx.CRACKS, 0xFFC94A, 2.2 * f);
            fx.sparks(Fx.RISE, 0xFFC94A, 0xFFFFFF, T, 2000, .09).p(20, 26, .014, 0).alpha(f);
        }
    }

    // ---- Oordeel van de Eerste Drager ---------------------------------------------------------

    private void judgement() {
        Vec3 O = up(T, 25);
        double open = env(10, 40, 196, 212), charge = env(176, 194, 196, 198), end = t - 196;
        fx.dark = Math.max(fx.dark, (float) (.55 * env(10, 44, 196, 214)));
        if (t > 148 && t < 196) fx.zone(T, ring.radius, B, lin(148, 196, t), .9 * s(148, 156, t));
        fx.draw(Fx.DISC, Fx.RUNE, A, B, O).pr(s(10, 44, t)).ry(t * .01).scale(17 * open).alpha(1.1 * open);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, up(O, 1.2)).pr(s(16, 50, t)).ry(-t * .016).scale(9 * open).alpha(.8 * open).seed(7);
        for (int i = 0; i < 10; i++) { // elke ring ontbrandt zodra zijn patroon op het veld verschijnt
            RingType e = tone(i);
            double due = 48 + i * 14, lit = t < due ? 0 : Math.max(.45, Math.exp(-(t - due) * .08)), a = i * TAU / 10 + t * .01, in = s(180, 195, t);
            Vec3 at = O.add(polar(a, 13 * open * (1 - .8 * in)));
            fx.ring(e.colorA, e.colorB, at, 2.3 * open, .2, 1 + 2.4 * lit).rx(Math.PI / 2 * (1 - lit) + t * .03).ry(t * .04 + i).alpha(open * (.35 + .65 * Math.min(1, lit * 2)));
            fx.glow(e.colorA, e.colorB, at, 4.5 * lit, 2).alpha(lit * open);
            double beam = t < due ? 0 : Math.exp(-(t - due) * .2);
            if (beam > .03) {
                Vec3 to = T.add(polar(a, 4)), d = to.subtract(at);
                fx.draw(Fx.TUBE, Fx.ENERGY, e.colorA, e.colorB, at).along(d).p(1.2, 5, .3, 0).scale(.9 * beam, d.length(), .9 * beam).alpha(1.6 * beam);
                boom(to, due, 6, .4, false);
            }
            if (charge > 0) fx.ribbon(e.colorA, e.colorB, List.of(at, at.lerp(up(T, 8), .6), up(T, 1)), .3, .1).alpha(charge);
        }
        fx.light(O, 44, A, 1.3 * open);
        boom(T, 196, 18, 1.0, true);
        if (end >= 0) {
            double d = end / 24, f = 1 - s(.3, 1, d);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, T).p(1.1, 6, .3, 0).scale(3.2 * f + .1, 55, 3.2 * f + .1).alpha(.9 * f);
            for (int i = 0; i < 10; i++) {
                List<Vec3> w = new ArrayList<>();
                for (int j = 0; j <= 14; j++) w.add(up(T, j * 2.4).add(polar(i * TAU / 10 + j * .35 + t * .12, 6.5 + 9 * out(d) * (1 - j / 18.0))));
                fx.ribbon(tone(i).colorA, tone(i).colorB, w, .7, .1).alpha(1.4 * f);
            }
            fx.ground(T, 22 * out(d * 3), Fx.CRACKS, A, 2.2 * f);
            fx.sparks(Fx.BURST, A, B, up(T, 3), 3000, .15).p(32, 6, 0, 0).pr(d).seed(1);
        }
    }
}
