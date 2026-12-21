package dev.hitsparks.mixin;

import dev.hitsparks.Strike;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class HurtMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void hitsparks$confirm(DamageSource source, CallbackInfo ci) {
        LivingEntity target = (LivingEntity)(Object)this;
        if (Strike.supports(target)) Strike.confirm(target, source);
    }
}
