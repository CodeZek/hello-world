package nl.ascension.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.world.phys.Vec3;

/** Wat er op ringlevel 5 (en in de Ascended-vorm) bovenop een skill komt. Draait op dezelfde tijdlijn als Scenes. */
final class Mastery extends Stage {
    Mastery(Fx fx, Casts.Active c, float t, Vec3 caster, double tall, boolean own) {
        super(fx, c, t, caster, tall, own);
    }

    @Override
    void draw(int scene) {
        crown();
        switch (scene) {
            case 0 -> storm();
            case 1 -> flame();
            case 2 -> tide();
            case 3 -> frost();
            case 4 -> stone();
            case 5 -> wind();
            case 6 -> sun();
            case 7 -> shadow();
            case 8 -> binary();
            case 9 -> eternity();
            default -> { }
        }
    }

    /** Aureool achter de uitvoerder tijdens de aanloop. */
    private void crown() {
        double on = env(4, 20, 36, 48);
        Vec3 back = chest().add(0, .25, 0).subtract(F.scale(.9));
        fx.draw(Fx.DISC, Fx.RUNE, A, B, back).pr(s(2, 22, t)).along(F).ry(t * .03).scale(2.3).alpha(1.2 * on);
        fx.ring(A, B, back, 1.75 * on, .05, 3).along(F).ry(-t * .05).alpha(on);
        fx.sparks(Fx.RISE, B, 0xFFFFFF, C, 500, .045).p(3.4, 7, .016, 0).seed(9).alpha(on);
        fx.ground(C, 6 * out(t / 20), Fx.SIGIL, B, 1.1 * on);
    }

    /** Een hemeldraak kronkelt door de wolken en zes zuilen van bliksem sluiten het veld in. */
    private void storm() {
        double live = env(40, 60, 106, 122);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, up(T, 33)).pr(s(34, 62, t)).ry(t * .02).scale(21).alpha(1.1 * live);
        Path path = q -> up(T, 26 + 4 * Math.sin(q * .09)).add(polar(q * .075, 14 + 2.5 * Math.sin(q * .13)));
        serpent(path, 36, 124, 58, 1.5, live, 0x2E9BE0, 0xE8FBFF, 1);
        for (int n = 0; n < ring.impacts.length; n++) {
            double f = t < ring.impacts[n] ? 0 : Math.exp(-(t - ring.impacts[n]) * .16);
            for (int i = 0; i < 6 && f > .03; i++) {
                Vec3 at = T.add(polar(i * TAU / 6 + n * .5, 13));
                fx.draw(Fx.TUBE, Fx.ENERGY, A, B, at).p(1, 7, .3, 0).scale(.4 * f, 34, .4 * f).alpha(1.1 * f);
                fx.bolt(A, B, up(at, 32), at, .22, .12, n * 31L + i, f);
                fx.bolt(A, B, up(at, .5), up(T.add(polar((i + 1) * TAU / 6 + n * .5, 13)), .5), .10, .2, n * 17L + i, f);
            }
        }
    }

    /** Een tweede, blauwe draak spiegelt de eerste. */
    private void flame() {
        Path path = q -> {
            double k = lin(28, 72, q), j = lin(66, 88, q);
            Vec3 climb = up(C, .5 + 20 * k * k).add(polar(Math.PI + Math.min(q, 66) * .17, 2.2 + 6.5 * k));
            if (q <= 66) return climb;
            Vec3 p0 = up(C, .5 + 20 * Math.pow(lin(28, 72, 66), 2)).add(polar(Math.PI + 66 * .17, 2.2 + 6.5 * lin(28, 72, 66)));
            Vec3 pre = up(C, .5 + 20 * Math.pow(lin(28, 72, 65.5), 2)).add(polar(Math.PI + 65.5 * .17, 2.2 + 6.5 * lin(28, 72, 65.5)));
            Vec3 p1 = p0.add(p0.subtract(pre).scale(44 / 3.0)), p2 = up(T, 22).add(polar(0, 9)), p3 = up(T, .5);
            double i = 1 - j;
            return p0.scale(i * i * i).add(p1.scale(3 * i * i * j)).add(p2.scale(3 * i * j * j)).add(p3.scale(j * j * j));
        };
        serpent(path, 28, 89, 46, 1.15, s(28, 46, t), 0x2F7BFF, 0xC8F0FF, 1);
        double p = env(88, 94, 112, 138);
        if (p <= 0) return;
        double e = out(lin(88, 112, t));
        fx.draw(Fx.SPHERE, Fx.FIRE, 0x2F7BFF, 0xE0F6FF, up(T, 3)).p(.3, -.05, 0, 0).scale(6.5 * e).pr(s(90, 124, t) * .8).alpha(1.2);
        for (int i = 0; i < 8; i++) { // krans van vuurzuilen
            double a = i * TAU / 8 + t * .04;
            fx.draw(Fx.TUBE, Fx.FIRESPIN, i % 2 == 0 ? A : 0x2F7BFF, i % 2 == 0 ? 0xFFA838 : 0xA8DCFF, T.add(polar(a, 12))).p(.35, .25, 0, 0).seed(i).scale(1.5, 13 * out(lin(90 + i, 104 + i, t)), 1.5).pr(s(108, 138, t) * .7);
        }
        fx.sparks(Fx.TWISTER, 0x2F7BFF, 0xE0F6FF, T, 1500, .10).p(13, 26, .03, 5).seed(4).alpha(p);
    }

    /** Uit de waterzuil rijst de leviathan zelf. */
    private void tide() {
        Path path = q -> {
            double k = lin(100, 140, q);
            return up(T, -2 + 27 * Math.pow(k, .8)).add(polar((q - 100) * .2, 3 + 7 * Math.sin(k * Math.PI * .75)));
        };
        serpent(path, 100, 141, 44, 1.9, s(100, 110, t) * (1 - s(130, 140, t)), 0x1596C8, 0xB8FFF4, 1);
        double g = env(104, 112, 126, 140), e = out(lin(104, 126, t));
        for (int i = 0; i < 10 && g > 0; i++) { // de kring om het doelwit slaat naar buiten
            Vec3 at = T.add(polar(i * TAU / 10, 5 + 16 * e)).add(0, -.7, 0), d = at.subtract(T).multiply(1, 0, 1);
            fx.draw(Fx.WAVE, Fx.WATER, A, B, at).p(.45, 0, 0, 0).seed(i).ry(Math.atan2(d.x, d.z)).scale(2.6 + 5.5 * e, 7.5 * Math.sin(Math.PI * Math.min(1, e * .9 + .1)), 6).alpha(.93 * g);
        }
        fx.ground(T, 20 * e, Fx.CRACKS, A, 1.3 * g);
    }

    /** Poollicht rond het veld en een reusachtig sneeuwkristal dat mee breekt. */
    private void frost() {
        double on = env(50, 72, 104, 124);
        for (int i = 0; i < 2; i++) fx.draw(Fx.TUBE, Fx.AURORA, i == 0 ? 0x4CF0C0 : 0x9A7CFF, i == 0 ? 0x8FD8FF : 0xFF9AE0, up(T, 9 + i * 4)).p(1, 0, 0, 0).seed(i * 5).ry(t * .004 * (i == 0 ? 1 : -1)).scale(26 + i * 5, 17, 26 + i * 5).alpha(1.1 * on);
        double grow = out(lin(54, 78, t)), d = Math.max(0, t - 100), gone = 1 - s(8, 24, d);
        Vec3 at = up(T, 17);
        for (int arm = 0; arm < 6 && grow > 0 && gone > 0; arm++) {
            double a = arm * TAU / 6 + t * .012;
            Vec3 dir = polar(a, 1), side = polar(a + Math.PI / 2, 1), fly = dir.scale(d * .45).add(0, d * .2 - d * d * .02, 0);
            fx.draw(Fx.SHARD, Fx.ICE, A, B, at.add(fly)).seed(arm).along(dir).scale(2.6 * gone, 10 * grow * gone, 2.6 * gone);
            for (int b = 0; b < 3; b++) for (int k = -1; k <= 1; k += 2) {
                double g2 = out(lin(62 + b * 5, 78 + b * 5, t));
                fx.draw(Fx.SHARD, Fx.ICE, A, B, at.add(dir.scale((2.6 + b * 2.2) * grow)).add(fly.scale(1 + .2 * b))).seed(b + arm).along(dir.add(side.scale(k * 1.5))).scale(1.7 * gone, (3.9 - b * .8) * g2 * gone, 1.7 * gone);
            }
        }
        fx.glow(A, B, at, 7 * grow * gone, 2).alpha(.7 * on);
        fx.light(at, 30, B, 1.2 * on);
    }

    /** Twee kleinere vuisten slaan links en rechts mee. */
    private void stone() {
        for (int k = 0; k < 2; k++) {
            double hit = 92 + k * 8, show = s(50 + k * 6, 70 + k * 6, t), crumble = s(108, 126, t), fall = in(lin(hit - 10, hit, t));
            Vec3 at = T.add(R.scale(k == 0 ? 12 : -12)).subtract(F.scale(2));
            if (show > 0 && crumble < 1) {
                double yaw = Math.atan2(F.x, F.z), cy = Math.cos(yaw), sy = Math.sin(yaw), sc = .85, h = mix(mix(40, 24, show), .6, fall);
                for (int i = 0; i < FIST.length; i++) {
                    double[] p = FIST[i];
                    double x = p[0] * sc, z = p[2] * sc;
                    Vec3 q = at.add(x * cy + z * sy + (z(i) - .5) * 3 * crumble, h + p[1] * sc * (1 - crumble) - 2 * crumble, -x * sy + z * cy);
                    fx.draw(Fx.BLOCK, Fx.ROCK, A, B, q).p(1.1, .5, 0, 0).seed(i + 30).ry(yaw + crumble * i).rx(crumble * z(i) * 3).scale(p[3] * sc * 1.12 * (1 - .6 * crumble), p[4] * sc * 1.12 * (1 - .6 * crumble), p[5] * sc * 1.12 * (1 - .6 * crumble));
                }
                for (int i = 0; i < 5; i++) ring(at.add(0, h + (7.4 + i * 1.5) * sc, 0).subtract(F.scale(.6)), 2.9 + i % 2 * .3, 2.6).ry(t * .1).alpha(show * (1 - s(100, 112, t)));
            }
            boom(at, hit, 10, .6, true);
        }
        double q = env(84, 88, 110, 130);
        for (int i = 0; i < 16 && q > 0; i++) { // magma spuit uit de scheuren
            double a = i * TAU / 16 + .2;
            fx.draw(Fx.TUBE, Fx.FIRESPIN, 0xFF6A1E, 0xFFB850, T.add(polar(a, 14 + 3 * z(i)))).p(.3, .22, 0, 0).seed(i).scale(.9, (5 + 6 * z(i + 4)) * out(lin(85 + i % 4, 92 + i % 4, t)), .9).pr(s(96, 126, t) * .8).alpha(q);
        }
        fx.sparks(Fx.RISE, 0xFF6A1E, 0xFFE08A, T, 1500, .08).p(18, 18, .014, 0).alpha(q);
    }

    /** Vier dochterstormen cirkelen om de hoofdstorm. */
    private void wind() {
        double life = env(50, 70, 112, 122), tight = s(100, 112, t);
        for (int i = 0; i < 4; i++) {
            double a = i * TAU / 4 + t * .07, e = out(lin(50 + i * 4, 72 + i * 4, t));
            Vec3 at = T.add(polar(a, 13 * (1 - .9 * tight)));
            for (int k = 0; k < 2; k++) fx.draw(Fx.TUBE, Fx.WIND, k == 0 ? A : 0x59D9FF, B, at).p(2.9, 0, 0, 0).seed(i + k * 4).ry(-t * (.25 + k * .1)).scale(.9 + k * .6, 16 * e, .9 + k * .6).alpha(life);
            fx.sparks(Fx.TWISTER, A, B, at, 420, .07).p(5, 15, .03, 1).seed(i).alpha(life);
            for (int k = 0; k < 4; k++) ring(up(at, 2 + k * 3.6 * e), .9 + k * .55, 2).ry(-t * .3).alpha(life * e);
            fx.bolt(0x59D9FF, B, up(at, 15 * e), up(T, 20), .08, .22, i, life * e * .8);
        }
        Path path = q -> up(T, 2 + 28 * lin(62, 112, q)).add(polar((q - 62) * .17, 6.5 * (1 - .7 * s(102, 112, q))));
        serpent(path, 62, 112, 36, .95, s(62, 76, t) * (1 - s(109, 114, t)), 0x35C884, 0xE8FFF0, 1);
    }

    /** Zes kleine zonnen boven het zonnerad schieten mee. */
    private void sun() {
        double on = env(34, 56, 110, 122), fire = env(88, 91, 110, 117);
        Vec3 base = up(C, tall * .78 + 2.2).subtract(F.scale(3));
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * (i + .5) / 6, born = s(34 + i * 4, 52 + i * 4, t);
            Vec3 at = base.add(R.scale(Math.cos(a) * 7.5)).add(0, Math.sin(a) * 6, 0), to = T.add(polar(i * TAU / 6, 4)), d = to.subtract(at);
            double charge = s(60, 88, t);
            fx.draw(Fx.SPHERE, Fx.FIRE, A, B, at).p(.9, -.4, 0, 0).seed(i).scale(.95 * born * on * (1 + .25 * charge)).alpha(1.3);
            fx.glow(A, 0xFFFFFF, at, 3 * born * on, 2).alpha(.8);
            ring(at, 1.5 * born, 2 + charge).along(d).ry(t * .15).alpha(on);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, at).along(d).p(1.2, 7, .35, 0).scale(.6 * fire, d.length() * out(lin(87, 91, t)), .6 * fire).alpha(1.5 * fire);
        }
        fx.draw(Fx.DISC, Fx.RUNE, A, B, base.subtract(F.scale(.8))).pr(s(24, 56, t)).along(F).ry(t * .01).scale(9).alpha(.9 * on);
        double blast = env(110, 113, 124, 140);
        for (int i = 0; i < 12 && blast > 0; i++) { // zonnestralen over de grond
            Vec3 d = polar(i * TAU / 12, 1);
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, up(T, .8)).along(d.add(0, .06, 0)).p(.3, 5, .3, 0).scale(.8 * blast, 24 * out(lin(110, 120, t)), .8 * blast).alpha(1.2 * blast);
        }
    }

    /** Een bloedmaan boven de koepel, schimmen, en één snede door alles heen. */
    private void shadow() {
        double on = env(30, 52, 104, 122);
        Vec3 moon = up(T, 21).add(F.scale(20));
        fx.draw(Fx.SPHERE, Fx.FIRE, 0xB01030, 0xE0405A, moon).p(-.3, .0, 0, 0).scale(6.5 * on).alpha(.62);
        fx.glow(0xC81E3C, 0xC81E3C, moon, 15 * on, 0).alpha(.35);
        for (int i = 0; i < 6; i++) { // schimmen rond het veld, elk met een getrokken zwaard
            double a = i * TAU / 6 + .5, k = env(44 + i * 2, 50 + i * 2, 94, 100);
            Vec3 at = T.add(polar(a, 8.5)), in = polar(a, -1), side = polar(a + Math.PI / 2, 1);
            fx.smoke(0x07040D, 0x5A2A9A, up(at, .9), 1.5, i).alpha(.9 * k);
            fx.smoke(0x07040D, 0x5A2A9A, up(at, 1.9), .9, i + 9).alpha(.9 * k);
            fx.glow(0xFF4D88, 0xFFFFFF, up(at, 2).add(in.scale(.4)), .5, 1).alpha(1.3 * k);
            fx.ribbon(A, B, List.of(up(at, 1).add(side.scale(.8)), up(at, 1.5).add(side.scale(1.8)), up(at, 2.4).add(side.scale(3.1))), .10, .01).alpha(1.3 * k);
        }
        double d = t - 98;
        for (int i = 0; i < 3 && d > 0 && d < 20; i++) fx.draw(Fx.ARC, Fx.CUT, i == 1 ? B : A, 0xFFFFFF, up(T, 4)).pr(lin(i * 1.5, 9 + i * 1.5, d) * 1.35).ry(i * 2.1 + .4).rx(-.5 + i * .5).rz(.35 - i * .4).scale(30).alpha(1.6 * (1 - s(9, 19, d)));
    }

    /** Twee zwarte gaten draaien om elkaar en botsen. */
    private void binary() {
        double alive = env(44, 56, 109, 112), merge = s(84, 111, t), rad = 1.9 * s(44, 84, t);
        if (alive > 0) {
            double a = t * (.09 + .10 * merge);
            Vec3 at = up(T, 8).add(polar(a, 11.5 * (1 - merge))).add(0, 3 * Math.sin(a) * (1 - merge), 0);
            fx.draw(Fx.SPHERE, Fx.VOID, 0xFF9A4D, 0xFFE0C0, at).scale(rad);
            fx.draw(Fx.DISC, Fx.ACCRETION, 0xFF6A2A, 0xFFE0A0, at).rx(-.5).rz(.4).ry(-t * .05).p(.28, 0, 0, 0).seed(5).scale(rad * 3.8).alpha(alive * .9);
            fx.draw(Fx.TORUS, Fx.ENERGY, 0xFF9A4D, 0xFFFFFF, at).p(.10, 0, 0, 0).rx(Math.PI / 2).scale(rad * 1.3).alpha(alive * .6);
            List<Vec3> flow = new ArrayList<>(); // sterrenstof stroomt van het ene gat naar het andere
            for (int i = 0; i <= 12; i++) flow.add(at.lerp(up(T, 8), i / 12.0).add(polar(a + Math.PI / 2, 2.6 * Math.sin(i / 12.0 * Math.PI))));
            fx.ribbon(0xFF9A4D, B, flow, 1.1, .3).alpha(.8 * alive);
            fx.light(at, 18, 0xFF9A4D, 1.5 * alive);
        }
        if (t > 112) {
            double d = lin(112, 150, t), f = 1 - s(.4, 1, d);
            for (int i = 0; i < 3; i++) { // zwaartekrachtgolven
                fx.draw(Fx.SPHERE, Fx.SHIELD, i == 1 ? 0xFF9A4D : A, B, up(T, 8)).scale(40 * out(lin(i * .1, .7 + i * .1, d))).alpha(.8 * f);
                fx.wave(T, 46 * out(lin(i * .1, .8 + i * .1, d)), 1.2, i == 1 ? 0xFF9A4D : A, 1.9 * f);
            }
            fx.draw(Fx.DISC, Fx.ACCRETION, A, B, up(T, 8)).rx(.32).rz(.18).ry(t * .03).p(.05, 0, 0, 0).scale(30 * out(d * 2)).alpha(f);
        }
    }

    /** Een wijzerplaat op de grond, drie neerdalende ringen en een tweede zuil van licht. */
    private void eternity() {
        double plate = env(34, 62, 146, 156);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, up(T, .3)).pr(s(34, 74, t)).ry(-t * .01).scale(20).alpha(1.1 * plate);
        for (int i = 0; i < 12; i++) {
            double a = i * TAU / 12, e = out(lin(44 + i * 2, 56 + i * 2, t)), d = Math.max(0, t - 146);
            fx.draw(Fx.SHARD, Fx.METAL, A, B, T.add(polar(a, 20 + d * .8)).add(0, -.4 + d * .7 - d * d * .03, 0)).p(0, 1.6, 0, 0).rx(d * .1 * z(i)).scale(6, (i % 3 == 0 ? 9 : 5.5) * e, 6).alpha(1 - s(160, 170, t));
        }
        double give = s(104, 126, t);
        for (int i = 0; i < 2 && give > 0 && t < 162; i++) {
            double drop = in(lin(126 + i * 6, 139 + i * 6, t)), gone = 1 - s(150, 162, t);
            Vec3 at = up(T, mix(33 + i * 7, 1.2 + i * 2.5, drop));
            fx.ring(A, B, at, (16 + i * 4) * give, .7, 2.4).ry((i == 0 ? -1 : 1) * t * .04).alpha(gone);
            fx.draw(Fx.DISC, Fx.RUNE, A, B, at).pr(s(106, 130, t)).ry(-t * .02).scale((15.3 + i * 4) * give).alpha(.7 * gone);
        }
        Random r = new Random(8);
        for (int i = 0; i < 40; i++) { // stilgezette vonken van tijd
            Vec3 p = T.add(polar(r.nextDouble() * TAU, 4 + 18 * r.nextDouble())).add(0, 1 + 15 * r.nextDouble(), 0);
            fx.glow(A, 0xFFFFFF, p, .55 + .3 * Math.sin(t * .2 + i), 1).alpha(.9 * env(36 + i * .4, 50 + i * .4, 142, 147));
        }
        if (t > 146) {
            double d = lin(146, 170, t), f = 1 - s(.4, 1, d);
            for (int i = 0; i < 10; i++) { // de tien elementen worden één
                List<Vec3> w = new ArrayList<>();
                for (int j = 0; j <= 14; j++) w.add(up(T, j * 2.8).add(polar(i * TAU / 10 + j * .32 + t * .12, 8 + 8 * out(d) * (1 - j / 18.0))));
                fx.ribbon(tone(i).colorA, tone(i).colorB, w, .8, .1).alpha(1.4 * f);
            }
        }
    }
}
