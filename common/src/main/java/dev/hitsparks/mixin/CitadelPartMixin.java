package dev.hitsparks.mixin;

import dev.hitsparks.CitadelRig;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "com.github.alexthe666.alexsmobs.citadel.client.model.basic.BasicModelPart", remap = false)
abstract class CitadelPartMixin implements CitadelRig.Part {
    @Shadow public float rotationPointX, rotationPointY, rotationPointZ;
    @Shadow public float rotateAngleX, rotateAngleY, rotateAngleZ;

    @Override public void hitsparks$readPose(ModelPart target) {
        target.setPos(rotationPointX, rotationPointY, rotationPointZ);
        target.setRotation(rotateAngleX, rotateAngleY, rotateAngleZ);
    }
}
