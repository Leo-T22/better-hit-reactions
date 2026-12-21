package dev.hitsparks.mixin;

import dev.hitsparks.ImpactState;
import dev.hitsparks.GeoRig;
import dev.hitsparks.Strike;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
abstract class ImpactStateMixin implements ImpactState {
    @Unique private GeoRig.Hit hitsparks$geo;
    @Override public GeoRig.Hit hitsparks$geo() { return hitsparks$geo; }
    @Override public void hitsparks$geo(GeoRig.Hit hit) { hitsparks$geo = hit; }
    @Unique private float hitsparks$elapsed = -1f;

    @Override public float hitsparks$age() { return hitsparks$elapsed; }
    @Unique private Strike hitsparks$hit;
    @Override public Strike hitsparks$strike() { return hitsparks$hit; }
    @Unique private boolean hitsparks$external;
    @Override public boolean hitsparks$custom() { return hitsparks$external; }
    @Override public void hitsparks$set(float ticks, Strike strike, boolean custom) {
        hitsparks$external = custom;
        hitsparks$elapsed = ticks;
        hitsparks$hit = strike;
    }
}
