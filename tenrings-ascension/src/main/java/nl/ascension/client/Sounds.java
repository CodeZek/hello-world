package nl.ascension.client;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import nl.ascension.Ascension;
import nl.ascension.Net;
import nl.ascension.RingType;

/** Geluid per scène, op dezelfde tikken als het beeld. */
final class Sounds {
    private Sounds() {}

    static void at(Casts.Active a) {
        int t = a.age, scene = a.msg.scene();
        Vec3 c = a.msg.origin(), g = a.msg.target();
        // In de film zit je overal dichtbij.
        if (a.own && Casts.cinema() != null) c = g = Fx.mc().gameRenderer.getMainCamera().getPosition();
        if (scene == Net.ABSORB) {
            if (t == 2) Casts.play(Ascension.CHIME.get(), c, 1, .8F);
            if (t == 6) Casts.play(Ascension.CHARGE.get(), c, .9F, 1.35F);
            if (t == 44) Casts.play(Ascension.IMPACT.get(), c, .9F, 1.3F);
            if (t == 46) Casts.play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, c, .7F, 1);
            return;
        }
        if (scene == Net.DESCEND) {
            if (t == 2) Casts.play(Ascension.CHARGE.get(), c, 1.3F, .9F);
            if (t == 30) Casts.play(Ascension.WHIRL.get(), c, 1.5F, .6F);
            if (t == 44) Casts.play(Ascension.IMPACT.get(), c, 1.8F, .8F);
            return;
        }
        if (scene == Net.DEFEAT) {
            if (t == 4) Casts.play(Ascension.CHARGE.get(), c, 1.2F, 1);
            if (t == 60) Casts.play(Ascension.IMPACT.get(), c, 1.8F, .9F);
            if (t == 62) Casts.play(Ascension.CHIME.get(), c, 1.5F, .7F);
            return;
        }
        RingType r = RingType.of(scene);
        if (t == 1) Casts.play(Ascension.CHIME.get(), c, 1, .7F + scene * .05F);
        if (t == 14) Casts.play(Ascension.WHIRL.get(), c, 1, .9F);
        int first = r.impacts[0];
        if (t == Math.max(6, first - 50)) Casts.play(Ascension.CHARGE.get(), c, 1.1F, 1);
        for (int i = 0; i < r.impacts.length; i++) {
            if (t != r.impacts[i]) continue;
            boolean last = i == r.impacts.length - 1;
            if (scene == 7 && !last) Casts.play(Ascension.SLASH.get(), g, 1.4F, .9F + i * .07F);
            else Casts.play(Ascension.IMPACT.get(), g, last ? 2 : 1.1F, last ? .8F : 1.15F);
        }
        switch (scene) {
            case 0 -> { if (t == 40 || t == 62 || t == 78 || t == 94 || t == 104) Casts.play(SoundEvents.LIGHTNING_BOLT_THUNDER, g, 1.6F, .7F + (t % 5) * .08F); }
            case 1 -> {
                if (t == 30) Casts.play(SoundEvents.FIRECHARGE_USE, c, 1.4F, .5F);
                if (t == 66) Casts.play(SoundEvents.ENDER_DRAGON_GROWL, g, 1.6F, .8F);
            }
            case 2 -> { if (t == 26 || t == 56 || t == 104) Casts.play(SoundEvents.GENERIC_SPLASH, g, 1.8F, .4F); }
            case 3 -> {
                if (t == 40 || t == 52) Casts.play(SoundEvents.GLASS_PLACE, g, 1.6F, .5F);
                if (t == 100) Casts.play(SoundEvents.GLASS_BREAK, g, 2, .55F);
            }
            case 4 -> { if (t == 12 || t == 34 || t == 56) Casts.play(SoundEvents.WARDEN_EMERGE, c, 1.1F, .8F); }
            case 5 -> { if (t == 28 || t == 64 || t == 96) Casts.play(SoundEvents.ELYTRA_FLYING, g, .5F, 1.3F); }
            case 6 -> { if (t == 82) Casts.play(Ascension.BEAM.get(), c, 2, 1); }
            case 7 -> {
                if (t == 24) Casts.play(SoundEvents.ENDERMAN_TELEPORT, c, 1, .5F);
                if (t == 96) Casts.play(SoundEvents.ARMOR_EQUIP_CHAIN, c, 1, 1.4F);
            }
            case 8 -> {
                if (t == 44) Casts.play(SoundEvents.WARDEN_SONIC_CHARGE, g, 1.6F, .6F);
                if (t == 112) Casts.play(SoundEvents.WARDEN_SONIC_BOOM, g, 2, .6F);
            }
            case 9 -> {
                if (t == 30) Casts.play(Ascension.STOP.get(), c, 1.8F, 1);
                if (t > 44 && t < 100 && t % 12 == 0) Casts.play(SoundEvents.NOTE_BLOCK_HAT.value(), c, .7F, .6F);
                if (t == 146) Casts.play(SoundEvents.BELL_RESONATE, g, 2, .5F);
            }
            default -> { }
        }
    }
}
