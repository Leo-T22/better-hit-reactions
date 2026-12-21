package dev.hitsparks.mixin;

import dev.hitsparks.GeoRig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "com.geckolib.renderer.GeoEntityRenderer", remap = false)
abstract class GeoRendererMixin implements GeoRig.Renderer {}
