package dev.hitsparks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.GeoRig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "software.bernie.geckolib.util.RenderUtil", remap = false)
abstract class GeoBoneMixin {
    @Inject(method = "translateMatrixToBone", at = @At("HEAD"))
    private static void hitsparks$pose(PoseStack stack, @Coerce Object bone, CallbackInfo ci) {
        GeoRig.Scope.bone(stack, bone);
    }
}
