package dev.hitsparks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.Recoil;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
abstract class PartDrawMixin {
    @Inject(method = "translateAndRotate", at = @At("HEAD"))
    private void hitsparks$offset(PoseStack pose, CallbackInfo ci) {
        Recoil.draw((ModelPart)(Object)this, pose);
    }
}
