package dev.hitsparks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.GeoRig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.geckolib.util.RenderUtil", remap = false)
abstract class GeoBoneMixin {
    @Inject(method = "prepMatrixForBoneAndUpdateListeners", at = @At("HEAD"))
    private static void hitsparks$pose(PoseStack stack, @Coerce Object bone, @Coerce Object pass, CallbackInfo ci) {
        if (pass instanceof GeoRig.Pass geo && geo.hitsparks$draw() != null)
            geo.hitsparks$draw().apply(stack, bone);
    }
}
