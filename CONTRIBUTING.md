# Contributing mob compatibility

For a bug report, include the mob's entity ID, the mod and its version, your loader, and any other animation mods installed. Describe where you hit the mob and what moved incorrectly. A short clip from the side helps.

## Where to start

- If the mob bends at the wrong joint, check `role` and `Rig` in [Recoil.java](common/src/main/java/dev/hitsparks/Recoil.java). Look at the model's part names and parent-child relationships. Keep attached pieces such as a horse's muzzle and ears moving with their parent.
- If the whole model moves when you expect a joint to bend, check the fallback in `Recoil.begin` and how the rig identifies the body and legs.
- If nothing moves, check whether the renderer reaches the injection after `setupAnim` in [ImpactRendererMixin](common/src/main/java/dev/hitsparks/mixin/ImpactRendererMixin.java). Include the renderer class in your report if known.

## Head attachments and layers

Models based on `AgeableListModel` should list separate head pieces in `headParts()`. They share the head pivot during recoil. Pieces nested below the head inherit the transform automatically.

For an outer layer, call `copyPropertiesTo` on the parent model with the layer model as the argument. Matching part paths receive the same recoil during `translateAndRotate`. A layer with a different hierarchy or a custom drawing path may need an adapter.

## EMF models

EMF can replace the parts of an `AgeableListModel` after construction. During rig discovery, `Recoil.modelRoot` asks the EMF part for its public `getRoot()` before following vanilla parent links. This keeps EMF optional. The same joint detection and recoil calculations run for both paths.

When testing an animation pack, compare the same mob and hit direction with the pack disabled and enabled. Check that the legs stay planted, the head and its attachments move together, and extra layers follow the body. Include the EMF, ETF and pack versions in any report.

## GeckoLib 4

The dispatcher scopes each hit to its entity. GeoModelMixin reads the baked roots and GeoBoneMixin applies recoil before the local bone transform. GeoRigTest covers separate roots and animated parents. When reporting a rig, include the bone names, pivots and parent relationships for the torso and limbs.

## Citadel

[CitadelRig](common/src/main/java/dev/hitsparks/CitadelRig.java) reads the box hierarchy from the model's render roots. It uses field names for unnamed boxes and samples animated transforms without changing the original boxes. Check whether parent scale propagates to the children and whether the front legs are named as arms.

Renderers that skip the usual living entity render method can still receive recoil through the entity dispatcher. In that case the first box draw samples the pose. Verify both a normal renderer and an override, such as the tiger in the unofficial Alex's Mobs port, when changing this path.

## Checking a change

Add a minimal model hierarchy to [RigCheck.java](fabric/src/test/java/dev/hitsparks/RigCheck.java) when possible. Run `./gradlew :fabric:test` for the pose tests and `./gradlew build` for both loaders.

In game, try front and side hits, then hit again during recovery. Check that walking still works and any armor or extra layers stay aligned. Compare with a vanilla mob of similar shape. In your pull request, mention which loaders and mobs you tested.
