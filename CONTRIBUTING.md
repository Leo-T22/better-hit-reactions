# Contributing mob compatibility

For a bug report, include the mob's entity ID, the mod and its version, your loader, and any other animation mods installed. Describe where you hit the mob and what moved incorrectly. A short clip from the side helps.

## Where to start

- If the mob bends at the wrong joint, check `role` and `Rig` in [Recoil.java](common/src/main/java/dev/hitsparks/Recoil.java). Look at the model's part names and parent-child relationships. Keep attached pieces such as a horse's muzzle and ears moving with their parent.
- If the whole model moves when you expect a joint to bend, check the fallback in `Recoil.rock` and how the rig identifies the body and legs.
- If nothing moves, check whether the renderer reaches [ModelDrawMixin](common/src/main/java/dev/hitsparks/mixin/ModelDrawMixin.java) after `setupAnim` and [ImpactRendererMixin](common/src/main/java/dev/hitsparks/mixin/ImpactRendererMixin.java). Include the renderer class in your report if known.

## Resource packs and custom renderers

EMF may animate its parts during drawing. `Recoil.discover` resolves the EMF root when available, and `PartDrawMixin` adds the recoil to the pose stack as each part renders. Compare the same mob with the pack enabled and disabled.

Mobs that bypass `LivingEntityRenderer` use a separate path through `CustomRendererMixin`. Verify that the hit reaches the render state and that the entity dispatcher submits the model. GeckoLib 5 models use GeoRig through the render pass. The root carries the lean and the top leg joints cancel it before their own animation runs. Check the pivots and bone names in the model when debugging leg detection. GeoRigTest covers separate roots and animated parents.

## Citadel models

On 26.2, Alex’s Mobs Continued bundles Citadel under its own package. Its renderer draws boxes during submission. [CitadelRig](common/src/main/java/dev/hitsparks/CitadelRig.java) reads the animated pose on the first box draw and applies offsets only during that submission. Check the package and render path before adding support for another port.

Test a custom renderer such as the tiger and a model with unnamed boxes such as the snow leopard. For quadrupeds, check whether the model labels its front legs as arms. For insects, check every pair of legs.

## Checking a change

Add a minimal model hierarchy to [RigCheck.java](fabric/src/test/java/dev/hitsparks/RigCheck.java) when possible. Run `./gradlew :fabric:test` for the pose tests and `./gradlew build` for both loaders.

In game, try front and side hits, then hit again during recovery. Check that walking still works and any armor or extra layers stay aligned. Compare with a vanilla mob of similar shape. In your pull request, mention which loaders and mobs you tested.
