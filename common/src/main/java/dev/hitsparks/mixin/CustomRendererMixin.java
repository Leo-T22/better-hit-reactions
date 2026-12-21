package dev.hitsparks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.Recoil;
import dev.hitsparks.GeoRig;
import dev.hitsparks.CitadelRig;
import dev.hitsparks.Strike;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Custom renderers (including GeckoLib) can bypass LivingEntityRenderer completely.
@Mixin(EntityRenderDispatcher.class)
abstract class CustomRendererMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void hitsparks$custom(EntityRenderer<?> renderer, Entity entity, float yaw, float partial,
                                   PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        Recoil pending = null;
        GeoRig.Scope geo = null;
        Strike tilt = null;
        float age = 0;
        if (entity instanceof Mob mob && mob.deathTime == 0) {
            Strike hit = Strike.current(mob);
            if (hit != null) {
                age = mob.tickCount - hit.tick() + partial;
                float bodyYaw = Mth.rotLerp(partial, mob.yBodyRotO, mob.yBodyRot);
                if (renderer instanceof LivingEntityRenderer<?, ?> living) {
                    if (living.getModel() instanceof CitadelRig.Model model)
                        pending = Recoil.pending(model, hit, age, bodyYaw);
                } else if (renderer instanceof GeoRig.Renderer) {
                    geo = new GeoRig.Scope(new GeoRig.Hit(hit, age, bodyYaw, mob.getBbHeight(), mob.getBbWidth()));
                } else {
                    tilt = hit;
                }
            }
        }
        if (tilt != null) pose.pushPose();
        Recoil outer = Recoil.swap(pending);
        GeoRig.Scope previous = GeoRig.Scope.swap(geo);
        try {
            if (tilt != null) pose.mulPose(Recoil.wholeBody(tilt, age,
                    entity.getBbHeight(), entity.getBbWidth()));
            original.call(renderer, entity, yaw, partial, pose, buffers, light);
        } finally {
            Recoil.swap(outer);
            GeoRig.Scope.swap(previous);
            if (tilt != null) pose.popPose();
        }
    }
}
