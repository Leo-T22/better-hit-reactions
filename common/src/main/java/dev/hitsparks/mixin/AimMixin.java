package dev.hitsparks.mixin;

import dev.hitsparks.Strike;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class AimMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void hitsparks$aim(Player player, Entity target, CallbackInfo ci) {
        if (target instanceof LivingEntity living && Strike.supports(living)) Strike.aim(player, living);
    }
}
