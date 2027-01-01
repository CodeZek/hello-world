package nl.ascension.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Verkleint de krater van de originele ultimate. Op vlak land was die ongeveer 950.000 blokken groot;
 * met deze schaal blijft de vorm (krater, scheuren, opgestuwde rotsen) heel en past hij onder de 100.000.
 * Client en server gebruiken dezelfde vorm, dus het getekende litteken klopt met het echte gat.
 */
@Mixin(targets = "dev.tenrings.Footprint", remap = false)
public abstract class FootprintMixin {
    @Unique private static final double ascension$WIDE = 0.50;
    @Unique private static final double ascension$DEEP = 0.27;
    @Unique private boolean ascension$inside;

    @Shadow abstract int shape(int x, int z);
    @Shadow static int[] REACHES;
    @Shadow private static int[] LIMITS;
    @Shadow private static int[] HEAVES;

    @Inject(method = "shape", at = @At("HEAD"), cancellable = true)
    private void ascension$shrink(int x, int z, CallbackInfoReturnable<Integer> info) {
        if (ascension$inside) return;
        ascension$inside = true;
        int full;
        try {
            full = shape((int) Math.round(x / ascension$WIDE), (int) Math.round(z / ascension$WIDE));
        } finally {
            ascension$inside = false;
        }
        int small = (int) Math.round(full * ascension$DEEP);
        info.setReturnValue(full > 0 ? Math.max(1, small) : small);
    }

    @Inject(method = "sunk", at = @At("HEAD"), cancellable = true)
    private static void ascension$sunk(int depth, double r, int pass, CallbackInfoReturnable<Integer> info) {
        if (pass < 0 || depth <= 0) info.setReturnValue(0);
        else if (pass >= 7) info.setReturnValue(depth);
        else {
            int step = Math.min(pass, 5);
            int early = r <= REACHES[step] * ascension$WIDE ? Math.min(depth, (int) Math.ceil(LIMITS[step] * ascension$DEEP)) : 0;
            info.setReturnValue(pass == 6 ? Math.max(Math.min(depth, 11), early) : early);
        }
    }

    @Inject(method = "raised", at = @At("HEAD"), cancellable = true)
    private static void ascension$raised(int lift, double r, CallbackInfoReturnable<Integer> info) {
        for (int i = 0; i < 6; i++) {
            if (lift <= Math.ceil(HEAVES[i] * ascension$DEEP) && r <= REACHES[i] * ascension$WIDE) {
                info.setReturnValue(i);
                return;
            }
        }
        info.setReturnValue(6);
    }

    @Inject(method = "front", at = @At("RETURN"), cancellable = true)
    private static void ascension$front(float tick, CallbackInfoReturnable<Float> info) {
        info.setReturnValue(info.getReturnValueF() * (float) ascension$WIDE);
    }
}
