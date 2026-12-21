package dev.hitsparks.mixin;

import dev.hitsparks.CitadelRig;
import org.spongepowered.asm.mixin.*;

@Pseudo
@Mixin(targets = "com.github.alexthe666.alexsmobs.citadel.client.model.basic.BasicEntityModel", remap = false)
abstract class CitadelModelMixin implements CitadelRig.Model {
    @Shadow public abstract Iterable<?> parts();
    // Boxes reference their owner. Keep the cache on the model itself so
    // a resource reload can collect the entire graph together.
    @Unique private CitadelRig hitsparks$cached;

    @Override public CitadelRig hitsparks$rig() {
        if (hitsparks$cached == null) hitsparks$cached = new CitadelRig(this, parts());
        return hitsparks$cached;
    }
}
