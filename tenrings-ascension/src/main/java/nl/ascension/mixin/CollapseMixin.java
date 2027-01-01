package nl.ascension.mixin;

import net.minecraft.core.BlockPos;
import nl.ascension.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Harde teller: zodra het maximum is bereikt, stopt de originele ultimate met slopen. */
@Mixin(targets = "dev.tenrings.Collapse", remap = false)
public abstract class CollapseMixin {
    @Shadow private int changed;
    @Shadow private int pass;
    @Shadow private BlockPos ground;
    @Unique private int ascension$raised;

    @Inject(method = "raise", at = @At("RETURN"))
    private void ascension$count(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
        if (info.getReturnValueZ()) ascension$raised++;
    }

    /** advance() verandert hooguit 8 blokken per aanroep, dus 8 eerder stoppen houdt de grens exact. */
    @Inject(method = "advance", at = @At("HEAD"), cancellable = true)
    private void ascension$limit(CallbackInfo info) {
        if (changed - ascension$raised > Config.MAX_BLOCKS.get() - 8) {
            ground = null;
            pass = 8;
            info.cancel();
        }
    }
}
