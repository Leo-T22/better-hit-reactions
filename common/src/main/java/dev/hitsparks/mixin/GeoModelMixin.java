package dev.hitsparks.mixin;

import dev.hitsparks.GeoRig;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "software.bernie.geckolib.cache.object.BakedGeoModel", remap = false)
abstract class GeoModelMixin {
    @Inject(method = "topLevelBones", at = @At("RETURN"))
    private void hitsparks$model(CallbackInfoReturnable<List<?>> ci) {
        GeoRig.Scope.model(ci.getReturnValue());
    }
}
