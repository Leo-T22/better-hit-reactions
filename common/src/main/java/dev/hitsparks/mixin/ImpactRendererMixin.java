package dev.hitsparks.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.Recoil;
import dev.hitsparks.Strike;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class ImpactRendererMixin {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void hitsparks$rock(LivingEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                                int light, CallbackInfo ci, @Share("reaction") LocalRef<Recoil> reaction) {
        if (!Strike.supports(entity) || entity.deathTime != 0) return;
        Strike hit = Strike.current(entity);
        if (hit == null) return;
        var model = ((LivingEntityRenderer<?, ?>)(Object)this).getModel();
        reaction.set(Recoil.begin(model, pose, hit, entity.tickCount - hit.tick() + partial,
                Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot), entity.getBbHeight(), entity.getBbWidth()));
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void hitsparks$apply(CallbackInfo ci, @Share("reaction") LocalRef<Recoil> reaction) {
        if (reaction.get() != null) reaction.get().apply();
    }

    // Nested entity renders get an independent set of offsets, even on early return.
    @WrapMethod(method = RENDER)
    private void hitsparks$scope(LivingEntity entity, float yaw, float partial, PoseStack pose,
                                MultiBufferSource buffers, int light, Operation<Void> original) {
        Recoil previous = Recoil.swap(null);
        try {
            original.call(entity, yaw, partial, pose, buffers, light);
        } finally {
            Recoil.swap(previous);
        }
    }
}
