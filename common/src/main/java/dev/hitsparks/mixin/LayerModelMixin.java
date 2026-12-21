package dev.hitsparks.mixin;

import dev.hitsparks.Recoil;
import net.minecraft.client.model.EntityModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityModel.class)
abstract class LayerModelMixin {
    @Inject(method = "copyPropertiesTo", at = @At("RETURN"))
    private void hitsparks$linkLayer(EntityModel<?> layer, CallbackInfo ci) {
        Recoil.copyLayer((EntityModel<?>)(Object)this, layer);
    }
}
