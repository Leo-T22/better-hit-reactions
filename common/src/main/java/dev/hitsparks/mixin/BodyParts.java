package dev.hitsparks.mixin;

import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AgeableListModel.class)
public interface BodyParts {
    @Invoker("headParts") Iterable<ModelPart> hitsparks$headParts();
    @Invoker("bodyParts") Iterable<ModelPart> hitsparks$bodyParts();
}
