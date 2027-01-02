package nl.ascension.client;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import nl.ascension.Ascended;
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
        if (scene == Net.TRANSFORM || scene == Net.PHASE) {
            int burst = scene == Net.PHASE ? 60 : Ascended.BURST;
            if (t == 1) Casts.play(Ascension.CHIME.get(), c, 1.2F, .6F);
            if (t == burst - 60) Casts.play(Ascension.ASCEND.get(), c, 1.6F, scene == Net.PHASE ? .85F : 1);
            if (t == 20 || t == 40) Casts.play(Ascension.WHIRL.get(), c, .9F, .7F + t * .012F);
            if (t == burst) Casts.play(Ascension.IMPACT.get(), c, 1.6F, .9F);
            if (t == burst + 2 && scene == Net.PHASE) Casts.play(SoundEvents.WITHER_SPAWN, c, .7F, .7F);
            return;
        }
        if (scene == Net.LEVEL) {
            if (t == 1) Casts.play(Ascension.CHIME.get(), c, .9F, .9F + a.msg.level() * .1F);
            if (t == 3) Casts.play(a.msg.level() == 5 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, c, .6F, 1.1F);
            return;
        }
        RingType r = RingType.of(scene);
        if (r.fused()) {
            int join = r == RingType.DELUGE || r == RingType.ENDTIME ? 40 : 38;
            if (t == join - 30) Casts.play(Ascension.FUSION.get(), c, 1.5F, 1); // de klap valt anderhalve seconde na het begin
        }
        if (t == 1) Casts.play(Ascension.CHIME.get(), c, 1, .7F + scene % 10 * .05F);
        if (t == 14) Casts.play(Ascension.WHIRL.get(), c, 1, .9F);
        int first = r.impacts[0];
        if (t == Math.max(6, first - 50)) Casts.play(Ascension.CHARGE.get(), c, 1.1F, 1);
        for (int i = 0; i < r.impacts.length; i++) {
            if (t != r.impacts[i]) continue;
            boolean last = i == r.impacts.length - 1;
            if ((scene == 7 || r == RingType.ECLIPSE) && !last) Casts.play(Ascension.SLASH.get(), g, 1.4F, .9F + i * .07F);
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
            case 10 -> {
                if (t == 52 || t == 76 || t == 98) Casts.play(SoundEvents.GENERIC_SPLASH, g, 2, .35F);
                if (t == 62 || t == 84 || t == 104 || t == 120 || t == 150) Casts.play(SoundEvents.LIGHTNING_BOLT_THUNDER, g, 1.7F, .6F + (t % 5) * .07F);
                if (t == 128) Casts.play(SoundEvents.ENDER_DRAGON_GROWL, g, 1.5F, .6F);
            }
            case 11 -> {
                if (t == 42 || t == 74 || t == 106 || t == 134) Casts.play(SoundEvents.ELYTRA_FLYING, g, .6F, 1.1F);
                if (t == 44 || t == 70) Casts.play(SoundEvents.FIRECHARGE_USE, g, 1.8F, .4F);
                if (t == 78) Casts.play(SoundEvents.ENDER_DRAGON_GROWL, g, 1.5F, .9F);
                if (t == 158) Casts.play(SoundEvents.PHANTOM_DEATH, g, 2, .5F);
            }
            case 12 -> {
                if (t == 44 || t == 60) Casts.play(SoundEvents.WARDEN_EMERGE, g, 1.5F, .6F);
                if (t == 56 || t == 72 || t == 108) Casts.play(SoundEvents.GLASS_PLACE, g, 1.8F, .4F);
                if (t == 88) Casts.play(Ascension.WHIRL.get(), g, 1.6F, .5F);
                if (t == 142 || t == 145) Casts.play(SoundEvents.GLASS_BREAK, g, 2, .45F);
            }
            case 13 -> {
                if (t == 58) Casts.play(SoundEvents.WARDEN_SONIC_CHARGE, g, 1.4F, .5F);
                if (t == 92) Casts.play(SoundEvents.BELL_RESONATE, g, 2, .5F);
                if (t == 148) Casts.play(Ascension.BEAM.get(), g, 2, .8F);
            }
            case 14 -> {
                if (t == 44) Casts.play(Ascension.STOP.get(), c, 1.9F, .8F);
                if (t > 58 && t < 144 && t % Math.max(3, 14 - t / 12) == 0) Casts.play(SoundEvents.NOTE_BLOCK_HAT.value(), g, .8F, .6F);
                if (t == 110) Casts.play(SoundEvents.WARDEN_SONIC_CHARGE, g, 1.8F, .5F);
                if (t == 154) Casts.play(SoundEvents.WARDEN_SONIC_BOOM, g, 2, .5F);
                if (t == 182) Casts.play(SoundEvents.BELL_RESONATE, g, 2, .5F);
            }
            case 15 -> { if (t >= 48 && t < 188 && (t - 48) % 14 == 0) Casts.play(Ascension.CHIME.get(), g, 1.5F, .6F + (t - 48) / 14 * .08F); }
            default -> { }
        }
    }
}
