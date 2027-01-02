package nl.ascension;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Aangekondigde inslagen op de grond: elke bewaker heeft zijn eigen patroon. */
final class Hazards {
    private static final List<Live> LIVE = new ArrayList<>();

    private record Live(ServerLevel level, LivingEntity owner, RingType ring, Net.Zone zone, long due, float damage) {}

    private Hazards() {}

    static void clear() {
        LIVE.clear();
    }

    static void tick() {
        for (Iterator<Live> it = LIVE.iterator(); it.hasNext();) {
            Live h = it.next();
            if (h.level.getGameTime() < h.due) continue;
            it.remove();
            if (!h.owner.isAlive()) continue;
            double r = h.zone.radius();
            Vec3 at = h.zone.at();
            for (LivingEntity v : h.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r, 5, r), e -> SkillCast.harms(h.owner, e))) {
                Vec3 d = v.position().subtract(at);
                if (d.x * d.x + d.z * d.z > r * r) continue;
                if (v.hurt(SkillCast.source(h.owner), h.damage * 0.85F * Config.BOSS_DAMAGE.get().floatValue())) {
                    SkillCast.afflict(h.ring, v, 0);
                    v.push(d.x * 0.12, 0.35, d.z * 0.12);
                    v.hurtMarked = true;
                }
            }
        }
    }

    static void pattern(RingGuardian boss, LivingEntity prey, RingType style, boolean enraged) {
        ServerLevel level = (ServerLevel) boss.level();
        RandomSource rnd = boss.getRandom();
        Vec3 o = boss.position(), p = prey.position();
        Vec3 f = p.subtract(o).multiply(1, 0, 1).normalize();
        if (f.lengthSqr() < 0.5) f = Vec3.directionFromRotation(0, boss.getYRot());
        Vec3 s = new Vec3(-f.z, 0, f.x);
        double yaw = Math.atan2(f.z, f.x);
        List<Net.Zone> z = new ArrayList<>();
        switch (style) {
            case STORM -> { // bliksem die je op de hielen zit
                Vec3 run = prey.getDeltaMovement().multiply(1, 0, 1);
                for (int i = 0; i < (enraged ? 7 : 4); i++) add(z, p.add(run.scale(i * 9)).add(s.scale((i % 3 - 1) * 1.5)), 2.6, 18 + i * 7);
            }
            case FLAME -> { // vuurspoor, bij woede als waaier
                for (int k = enraged ? -1 : 0; k <= (enraged ? 1 : 0); k++)
                    for (int i = 1; i <= 9; i++) add(z, o.add(polar(yaw + k * 0.45, i * 2.4)), 1.9, 14 + i * 2);
            }
            case TIDE -> { // kringen die naar buiten rollen
                for (int w = 1; w <= (enraged ? 4 : 3); w++)
                    for (int i = 0; i < 6 + w * 3; i++) add(z, o.add(polar(i * Math.PI * 2 / (6 + w * 3) + w, w * 3.6)), 2, 14 + w * 11);
            }
            case FROST -> { // ijsster
                int arms = enraged ? 8 : 6;
                for (int a = 0; a < arms; a++)
                    for (int i = 1; i <= 5; i++) add(z, o.add(polar(yaw + a * Math.PI * 2 / arms, i * 2.9)), 1.7, 22 + i * 2);
            }
            case STONE -> { // één grote klap met brokstukken eromheen
                add(z, p, 5.5, 30);
                for (int i = 0; i < (enraged ? 9 : 5); i++) add(z, p.add(polar(rnd.nextDouble() * 6.28, 7 + rnd.nextDouble() * 5)), 2.4, 38 + rnd.nextInt(14));
            }
            case WIND -> { // spiraal
                for (int i = 0; i < (enraged ? 24 : 15); i++) add(z, o.add(polar(yaw + i * 0.62, 2 + i * 0.75)), 1.9, 14 + i * 2);
            }
            case SUN -> { // zonnestralen over het hele veld
                for (int i = 0; i < (enraged ? 18 : 11); i++) add(z, p.add(polar(rnd.nextDouble() * 6.28, Math.sqrt(rnd.nextDouble()) * 12)), 2.5, 22 + i * 2);
                add(z, p, 2.5, 24);
            }
            case SHADOW -> { // kruis door het doelwit
                for (int i = -4; i <= 4; i++) {
                    add(z, p.add(polar(yaw + 0.785, i * 2.4)), 1.7, 20 + Math.abs(i));
                    add(z, p.add(polar(yaw - 0.785, i * 2.4)), 1.7, (enraged ? 27 : 20) + Math.abs(i));
                }
            }
            case VOID -> { // ring met één opening, daarna het midden
                int gap = rnd.nextInt(12);
                for (int i = 0; i < 12; i++) if (i != gap && i != (gap + 1) % 12) add(z, p.add(polar(i * Math.PI / 6, 5.5)), 2.1, 22);
                add(z, p, 4, 38);
                if (enraged) for (int i = 0; i < 12; i++) add(z, p.add(polar(i * Math.PI / 6, 10)), 2.3, 50);
            }
            case ETERNITY -> { // leent de patronen van alle eerdere bewakers
                pattern(boss, prey, RingType.of(rnd.nextInt(9)), enraged);
                if (enraged) pattern(boss, prey, RingType.of(rnd.nextInt(9)), false);
                return;
            }
            default -> { }
        }
        List<Net.Zone> placed = new ArrayList<>();
        for (Net.Zone h : z) {
            Net.Zone g = new Net.Zone(SkillCast.ground(level, h.at().add(0, 1.5, 0), boss), h.radius(), h.delay());
            placed.add(g);
            LIVE.add(new Live(level, boss, style, g, level.getGameTime() + h.delay(), boss.ring == RingType.FIRST ? 14 : style.damage));
        }
        Net.near(level, o, new Net.Zones(style.ordinal(), placed));
    }

    private static Vec3 polar(double a, double r) {
        return new Vec3(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    private static void add(List<Net.Zone> z, Vec3 at, double r, int delay) {
        z.add(new Net.Zone(at, (float) r, delay));
    }
}
