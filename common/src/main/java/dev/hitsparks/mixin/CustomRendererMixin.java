package dev.hitsparks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.ImpactState;
import dev.hitsparks.GeoRig;
import dev.hitsparks.CitadelRig;
import dev.hitsparks.Recoil;
import dev.hitsparks.Strike;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
abstract class CustomRendererMixin {
    // GeckoLib can replace createRenderState entirely. Capture its actual result
    // at the dispatcher boundary before the entity is discarded for drawing.
    @WrapOperation(method = "extractEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"))
    private EntityRenderState hitsparks$extract(EntityRenderer<?, ?> renderer, Entity entity, float partial,
                                                Operation<EntityRenderState> original) {
        EntityRenderState state = original.call(renderer, entity, partial);
        Strike hit = entity instanceof LivingEntity target && target.deathTime == 0 && Strike.supports(target)
                ? Strike.current(target) : null;
        float age = hit == null ? -1 : entity.tickCount - hit.tick() + partial;
        ((ImpactState)state).hitsparks$set(age, hit, !(renderer instanceof LivingEntityRenderer<?, ?, ?>));
        ((ImpactState)state).hitsparks$geo(hit != null && renderer instanceof GeoRig.Renderer && entity instanceof LivingEntity living
                ? new GeoRig.Hit(hit, age, net.minecraft.util.Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot),
                        state.boundingBoxHeight, state.boundingBoxWidth) : null);
        return state;
    }

    @WrapOperation(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void hitsparks$custom(EntityRenderer<?, ?> renderer, EntityRenderState state, PoseStack pose,
                                  SubmitNodeCollector nodes, CameraRenderState camera, Operation<Void> original) {
        ImpactState impact = (ImpactState)state;
        boolean apply = impact.hitsparks$geo() == null && impact.hitsparks$custom() && impact.hitsparks$strike() != null;
        CitadelRig.Draw draw = null;
        if (impact.hitsparks$strike() != null && state instanceof LivingEntityRenderState living
                && renderer instanceof LivingEntityRenderer<?, ?, ?> mob && mob.getModel() instanceof CitadelRig.Model model) {
            draw = model.hitsparks$rig().begin(impact.hitsparks$strike(), impact.hitsparks$age(), living.bodyRot);
            apply = draw == null;
        }
        if (apply) pose.pushPose();
        CitadelRig.Draw previous = CitadelRig.swap(draw);
        try {
            if (apply) pose.mulPose(Recoil.wholeBody(impact.hitsparks$strike(), impact.hitsparks$age(),
                    state.boundingBoxHeight, state.boundingBoxWidth));
            original.call(renderer, state, pose, nodes, camera);
        } finally {
            CitadelRig.swap(previous);
            if (apply) pose.popPose();
        }
    }
}
