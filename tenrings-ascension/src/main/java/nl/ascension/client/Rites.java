package nl.ascension.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.world.phys.Vec3;
import nl.ascension.Ascended;
import nl.ascension.Net;
import nl.ascension.RingType;

/** Scènes die geen aanval zijn: ringen opnemen, bewakers, levels en de Ascended-vorm. */
final class Rites extends Stage {
    Rites(Fx fx, Casts.Active c, float t, Vec3 caster, double tall, boolean own) {
        super(fx, c, t, caster, tall, own);
    }

    @Override
    void draw(int scene) {
        switch (scene) {
            case Net.ABSORB -> absorb();
            case Net.DESCEND -> descend();
            case Net.DEFEAT -> defeat();
            case Net.TRANSFORM -> transform();
            case Net.PHASE -> rebirth();
            case Net.LEVEL -> levelUp();
            default -> { }
        }
    }

    // ---- ring opnemen ------------------------------------------------------------------------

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
        if (ring == RingType.FIRST) for (int i = 0; i < 10; i++) { // alle tien de ringen gaan hem voor
            double a = i * TAU / 10 + t * .05, k = in(lin(22 + i, 42 + i * .2, t));
            Vec3 p = sky.add(polar(a, 11.5 * open)).lerp(up(T, .6).add(polar(a, 7)), k);
            fx.ring(tone(i).colorA, tone(i).colorB, p, 1.7 * open, .15, 2.4).rx(t * .06 + i).alpha(1 - s(58, 72, t));
            fx.glow(tone(i).colorA, tone(i).colorB, p, 3.4, 2).alpha(.7 * open);
            fx.draw(Fx.TUBE, Fx.ENERGY, tone(i).colorA, tone(i).colorB, T.add(polar(a, 7))).p(1, 5, .2, 0).scale(.7, 24 * out(lin(43, 48, t)), .7).alpha(1.2 * env(43, 45, 52, 72));
        }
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
        if (ring == RingType.FIRST) for (int i = 0; i < 10; i++) { // de ringen verlaten hem één voor één
            double a = i * TAU / 10 + t * .06, k = s(4 + i * 3, 30 + i * 3, t);
            Vec3 p = heart.add(polar(a, 1 + 5 * k)).add(0, 9 * k * k, 0);
            fx.ring(tone(i).colorA, tone(i).colorB, p, .9 * k, .08, 2.6).rx(t * .1 + i).alpha(f);
            fx.ribbon(tone(i).colorA, tone(i).colorB, List.of(p, p.lerp(heart, .5).add(polar(a + 1, 1)), heart), .18, .02).alpha(k * f);
        }
        boom(heart, 60, 9, .8, false);
        if (t > 60) fx.draw(Fx.TUBE, Fx.ENERGY, A, B, C).p(1, 5, .2, 0).scale(1.5 * f, 46 * out(lin(60, 68, t)), 1.5 * f).alpha(1.4 * f);
    }

    // ---- Ascended-vorm ------------------------------------------------------------------------

    private void transform() {
        int burst = Ascended.BURST;
        double gather = env(4, 24, burst - 3, burst), after = t - burst, f = 1 - s(98, 118, t);
        fx.dark = (float) (.66 * env(6, 34, 98, 119));
        fx.desat = (float) (.5 * env(44, 62, burst - 1, burst + 1));
        fx.vignette = (float) (.4 * env(6, 30, 80, 110));
        Vec3 heart = chest();
        fx.ground(C, 7 * out(t / 30), Fx.SIGIL, A, 1.8 * f);
        for (int i = 0; i < 10; i++) { // de tien ringen: wijde baan, dan een aureool achter de rug
            RingType e = tone(i);
            double a = i * TAU / 10 + t * .09 + .0016 * t * t * (after < 0 ? 1 : 0), halo = s(30 + i * 1.2, 54 + i * 1.2, t);
            Vec3 orbit = heart.add(polar(a, mix(.6, 3.4, out(t / 24)))).add(0, Math.sin(a * 2 + t * .05) * .8, 0);
            double b = i * TAU / 10 + t * .03;
            Vec3 crown = heart.add(0, .35, 0).subtract(F.scale(.9)).add(R.scale(Math.cos(b) * 2.1)).add(0, Math.sin(b) * 2.1, 0);
            Vec3 p = orbit.lerp(crown, halo);
            fx.ring(e.colorA, e.colorB, p, mix(.5, .42, halo), .05, 2.4).along(UP.lerp(F, halo)).ry(t * .1).alpha(s(2, 10, t) * f);
            fx.glow(e.colorA, e.colorA, p, .9, 1).alpha(.35 * s(4, 14, t) * f);
            // gekleurde stromen spiralen naar het hart
            List<Vec3> w = new ArrayList<>();
            for (int j = 0; j <= 12; j++) {
                double q = j / 12.0;
                w.add(C.lerp(heart, q).add(polar(a + q * 4, 5.5 * (1 - q))));
            }
            fx.ribbon(e.colorA, e.colorA, w, .03, .11).alpha(.75 * gather * s(16 + i * 2, 26 + i * 2, t));
        }
        fx.sparks(Fx.INFLOW, 0xFFB545, A, heart, 800, .024).p(9, 0, .03, 1).alpha(gather);
        fx.sparks(Fx.RISE, 0xFFB545, A, C, 320, .028).p(4.5, 10, .016, 0).alpha(s(6, 20, t) * f);
        fx.light(heart, 16, A, 1.3 * gather);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, heart.add(0, .35, 0).subtract(F.scale(1.1))).pr(s(34, 62, t)).along(F).ry(t * .02).scale(2.9).alpha(1.2 * s(34, 44, t) * f);
        fx.glow(0xFFB545, 0xFFFFFF, heart, 1.7 * s(40, burst, t), 2).alpha(.9 * gather);
        shake(.5 * gather * s(30, burst, t), C);
        if (after >= 0) {
            boom(C, burst, 9, .5, true);
            double open = out(after / 16), wave = after / 30;
            wings(heart.add(0, .25, 0), F.scale(-1), R, mix(5.4, Aura.SPAN, s(100, 119, t)), open, Math.sin(t * .16) * .7, Aura.WING, A, 1.0 * (1 - s(104, 120, t)));
            fx.draw(Fx.TUBE, Fx.ENERGY, A, B, C).p(1.05, 5, .25, 0).scale(1.0 * Math.exp(-after * .09), 48 * out(after / 7), 1.0 * Math.exp(-after * .09)).alpha(.8 * Math.exp(-after * .08));
            for (int i = 0; i < 10; i++) { // schokgolf in tien kleuren
                RingType e = tone(i);
                fx.ring(e.colorA, e.colorB, up(C, .4 + i * .25), 1 + (14 + i) * out(wave), .07, 2.6).alpha(1 - s(.25, .9, wave));
            }
            fx.sparks(Fx.BURST, 0xFFB545, A, heart, 1100, .045).p(17, 5, 0, 0).pr(Math.min(1, after / 34)).seed(4);
            fx.ground(C, 13 * out(after / 12), Fx.CRACKS, A, 1.6 * (1 - s(84, 112, t)));
            fx.light(up(heart, 1), 22, A, 1.5 * Math.exp(-after * .03));
        }
    }

    // ---- de Eerste Drager staat weer op -------------------------------------------------------

    private void rebirth() {
        double gather = env(4, 20, 57, 60), after = t - 60, f = 1 - s(84, 106, t);
        boolean last = rank == 3;
        Vec3 heart = up(C, tall * .6);
        fx.dark = (float) (.6 * env(4, 24, 60, 84));
        fx.ground(C, 9 * out(t / 26), Fx.SIGIL, last ? 0xFF4A4A : 0xB98CFF, 1.9 * f);
        for (int i = 0; i < 10; i++) {
            RingType e = tone(i);
            double a = i * TAU / 10 + t * .1, far = mix(9, .8, in(lin(10, 59, t)));
            Vec3 p = heart.add(polar(a, far)).add(0, Math.sin(a * 2) * far * .2, 0);
            if (after < 0) {
                fx.ring(e.colorA, e.colorB, p, .8, .07, 2.6).rx(t * .1 + i).alpha(s(2, 10, t));
                fx.ribbon(e.colorA, e.colorB, List.of(p, p.lerp(heart, .45).add(polar(a - 1, far * .25)), heart), .25, .03).alpha(1.2 * gather);
            } else {
                fx.draw(Fx.TUBE, Fx.ENERGY, e.colorA, e.colorB, C.add(polar(a, 4 + 14 * out(after / 26)))).p(1, 5, .25, 0).scale(.7 * f, 26 * out(after / 6), .7 * f).alpha(.7 * f);
            }
        }
        fx.sparks(Fx.INFLOW, 0xFFB545, A, heart, 1300, .05).p(15, 0, .03, 1).alpha(gather);
        fx.glow(last ? 0xFF6A6A : 0xC9A2FF, 0xFFFFFF, heart, 5 * s(10, 58, t), 2).alpha(gather);
        fx.light(heart, 30, A, 2 * s(4, 40, t) * f);
        shake(.9 * gather * s(20, 58, t), C);
        boom(C, 60, 14, .8, true);
        if (after >= 0) {
            fx.sparks(Fx.BURST, 0xFFB545, A, heart, 1700, .08).p(24, 6, 0, 0).pr(Math.min(1, after / 36)).seed(3);
            fx.draw(Fx.SPHERE, Fx.SHIELD, A, B, heart).scale(20 * out(after / 24)).alpha(1.1 * f);
        }
    }

    // ---- ring een level omhoog ----------------------------------------------------------------

    private void levelUp() {
        double f = 1 - s(26, 44, t), calm = own && fx.cam.distanceTo(chest()) < 1.6 ? .25 : 1; // door je eigen ogen: zicht vrij
        fx.ground(C, 3.6 * out(t / 12), Fx.SIGIL, A, 1.6 * f);
        for (int i = 0; i < rank; i++) {
            double k = out(lin(i * 3, 20 + i * 3, t));
            fx.ring(A, B, up(C, .1 + (calm < 1 ? .7 : 2.3) * k), (calm < 1 ? 1.9 : 1.15) + .2 * k, .04, 2.2).ry(t * .1).alpha(s(i * 3, i * 3 + 3, t) * (1 - s(.75, 1, k)));
        }
        fx.sparks(Fx.RISE, A, B, C, (int) ((rank == 5 ? 700 : 300) * (.4 + .6 * calm)), .022).p(2.4, 5, .02, 0).alpha(f);
        fx.light(up(C, 1), 9, A, 1.2 * f * (.5 + .5 * calm));
        if (rank == 5) { // meester
            if (calm == 1) fx.draw(Fx.TUBE, Fx.ENERGY, A, B, C).p(1, 5, .2, 0).scale(1.1 * f, 30 * out(t / 8), 1.1 * f).alpha(.45 * f);
            for (int i = 0; i < 6; i++) fx.draw(Fx.TUBE, Fx.ENERGY, A, B, C.add(polar(i * TAU / 6 + t * .04, 3.4))).p(1, 5, .2, 0).scale(.16 * f, 14 * out(t / 10), .16 * f).alpha(.9 * f);
            fx.wave(C, 16 * out(t / 30), 1, A, 1.6 * f);
        }
    }
}
