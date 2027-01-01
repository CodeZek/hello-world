package nl.ascension.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import nl.ascension.client.Director;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void ascension$film(BlockGetter level, Entity viewer, boolean away, boolean mirrored, float partial, CallbackInfo info) {
        Director.Place p = Director.camera(level, viewer, partial);
        if (p == null) return;
        detached = true;
        setRotation(p.yaw(), p.pitch());
        setPosition(p.eye().x, p.eye().y, p.eye().z);
    }
}
