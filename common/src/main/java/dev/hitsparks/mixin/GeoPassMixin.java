package dev.hitsparks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.GeoRig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.hitsparks.ImpactState;

@Pseudo
@Mixin(targets = "com.geckolib.renderer.base.RenderPassInfo", remap = false)
abstract class GeoPassMixin implements GeoRig.Pass {
    @Unique private GeoRig.Draw hitsparks$pose;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void hitsparks$prepare(@Coerce Object renderer, @Coerce Object state, PoseStack stack,
                                   @Coerce Object model, @Coerce Object camera, boolean visible, CallbackInfo ci) {
        if (renderer instanceof GeoRig.Renderer && state instanceof ImpactState impact && impact.hitsparks$geo() != null)
            hitsparks$pose = impact.hitsparks$geo().draw(model);
    }

    public GeoRig.Draw hitsparks$draw() { return hitsparks$pose; }
}
