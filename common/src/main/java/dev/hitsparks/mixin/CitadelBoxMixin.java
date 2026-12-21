package dev.hitsparks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.CitadelRig;
import dev.hitsparks.Recoil;
import it.unimi.dsi.fastutil.objects.ObjectList;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.github.alexthe666.citadel.client.model.AdvancedModelBox", remap = false)
abstract class CitadelBoxMixin implements CitadelRig.Box {
    @Shadow public String boxName;
    @Shadow public ObjectList<?> childModels;
    @Shadow public float scaleX, scaleY, scaleZ;
    @Shadow public boolean scaleChildren;

    @Override public String hitsparks$name() { return boxName; }
    @Override public Iterable<?> hitsparks$children() { return childModels; }

    @Override public void hitsparks$readScale(ModelPart target) {
        target.xScale = scaleChildren ? scaleX : 1;
        target.yScale = scaleChildren ? scaleY : 1;
        target.zScale = scaleChildren ? scaleZ : 1;
    }

    @Inject(method = "translateAndRotate", at = @At("HEAD"))
    private void hitsparks$offset(PoseStack stack, CallbackInfo ci) {
        Recoil.draw(this, stack);
    }
}
