package nl.ascension.client;

import java.util.List;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import nl.ascension.RingType;

/** Hoe iemand eruitziet zolang de Ascended-vorm duurt: vleugels, een aureool van tien ringen en een spoor van licht. */
final class Aura {
    private static final int A = RingType.FIRST.colorA, B = RingType.FIRST.colorB;

    static final int WING = 0xFFB545;
    static final double SPAN = 3.1;

    private Aura() {}

    /** left = resterende ticks; door de eigen ogen alleen licht langs de randen, zodat je zicht vrij blijft. */
    static void draw(Fx fx, AbstractClientPlayer p, float partial, float left, double alpha, double lift, boolean eyes) {
        float time = p.tickCount + partial;
        double f = alpha * Stage.s(0, 30, left); // dooft uit in de laatste anderhalve seconde
        if (left < 100) f *= .7 + .3 * Math.sin(time * .9); // waarschuwing: bijna voorbij
        Vec3 at = p.getPosition(partial).add(0, lift, 0);
        fx.light(at.add(0, 1.2, 0), 11, A, .95 * f);
        if (eyes) {
            fx.sparks(Fx.RISE, A, B, at.add(0, -.6, 0), 130, .025).p(2.6, 2.2, .012, 0).alpha(.7 * f);
            return;
        }
        double yaw = Math.toRadians(Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot));
        Vec3 front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), side = new Vec3(-front.z, 0, front.x);
        Vec3 speed = new Vec3(p.getX() - p.xOld, p.getY() - p.yOld, p.getZ() - p.zOld);
        double fast = Math.min(1, speed.length() * 1.6), flap = Math.sin(time * (.14 + .12 * fast));
        Vec3 spine = at.add(0, p.isCrouching() ? 1.15 : 1.35, 0).subtract(front.scale(.18));
        Stage.wings(fx, spine, front.scale(-1 - fast), side, p.onGround() ? 2.5 : SPAN, p.onGround() ? .6 : 1, flap, WING, A, .75 * f);
        Vec3 halo = at.add(0, 1.75, 0).subtract(front.scale(.42));
        for (int i = 0; i < 10; i++) {
            RingType e = RingType.ALL[i];
            double a = i * Math.PI / 5 + time * .025;
            Vec3 q = halo.add(side.scale(Math.cos(a) * .82)).add(0, Math.sin(a) * .82, 0);
            fx.ring(e.colorA, e.colorB, q, .15, .022, 2.2).along(front).alpha(f);
        }
        fx.ring(A, B, halo, .82, .016, 2.4).along(front).ry(time * .04).alpha(f);
        fx.draw(Fx.DISC, Fx.RUNE, A, B, halo.subtract(front.scale(.05))).pr(1).along(front).ry(-time * .015).scale(.8).alpha(.55 * f);
        fx.sparks(Fx.RISE, A, B, at, 200, .028).p(1.3, 2.8, .014, 0).seed(p.getId() % 50).alpha(f);
        if (fast > .15) for (int s = -1; s <= 1; s += 2) {
            Vec3 tip = spine.add(side.scale(s * 1.5)).add(0, .5, 0);
            fx.ribbon(A, B, List.of(tip, tip.subtract(speed.scale(2.5)), tip.subtract(speed.scale(6))), .07, .005).alpha(fast * f);
        }
        if (!p.onGround()) fx.glow(A, B, at.add(0, .05, 0), 1.1, 0).alpha(.35 * f);
    }
}
