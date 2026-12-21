package dev.hitsparks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.ParentPart;
import dev.hitsparks.Recoil;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
abstract class PartParentMixin implements ParentPart {
    @Unique private ModelPart hitsparks$parent;

    @Override public ModelPart hitsparks$parent() { return hitsparks$parent; }
    @Override public void hitsparks$parent(ModelPart parent) { hitsparks$parent = parent; }

    // Ageable models keep individual parts, discarding the named root after construction.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void hitsparks$link(List<?> cubes, Map<String, ModelPart> children, CallbackInfo ci) {
        for (ModelPart child : children.values()) {
            ((ParentPart)(Object)child).hitsparks$parent((ModelPart)(Object)this);
        }
    }

    @Inject(method = "translateAndRotate", at = @At("HEAD"))
    private void hitsparks$offset(PoseStack pose, CallbackInfo ci) {
        Recoil.draw((ModelPart)(Object)this, pose);
    }
}
