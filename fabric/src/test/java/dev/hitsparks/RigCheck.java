package dev.hitsparks;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;

public final class RigCheck {
    private final Map<ModelPart, Map<String, ModelPart>> tree = new IdentityHashMap<>();

    private ModelPart part(float x, float y, float z) {
        Map<String, ModelPart> children = new HashMap<>();
        ModelPart part = new ModelPart(List.of(), children);
        tree.put(part, children);
        part.setPos(x, y, z);
        return part;
    }

    @org.junit.Test
    public void recoilReversesAndSettles() {
        org.junit.Assert.assertTrue(Recoil.BODY.peak > 3f);
        org.junit.Assert.assertEquals(-0.44f, Recoil.BODY.sample(Recoil.BODY.peak + 8f), 0.001f);
        org.junit.Assert.assertTrue(Recoil.BODY.peak < Recoil.HEAD.peak);
        org.junit.Assert.assertTrue(Recoil.HEAD.peak < Recoil.ARMS.peak);
        for (var spring : List.of(Recoil.BODY, Recoil.HEAD, Recoil.ARMS)) {
            org.junit.Assert.assertEquals(0f, spring.sample(0), 0f);
            org.junit.Assert.assertEquals(1f, spring.sample(spring.peak), 0.001f);
            org.junit.Assert.assertTrue(spring.sample(12f) < -0.35f);
            org.junit.Assert.assertTrue(spring.sample(20f) > 0.12f);
            org.junit.Assert.assertEquals(0f, spring.sample(23.99f), 0.0001f);
            org.junit.Assert.assertEquals(0f, spring.sample(24f), 0f);
        }
    }

    // Materialize the draw matrices for tests that inspect joint positions.
    private static void pose(Recoil.Rig rig, Strike hit, float age, float yaw) {
        rig.pose(hit, age, yaw, (part, local) -> {
            local.translate(part.x, part.y, part.z).rotateZYX(part.zRot, part.yRot, part.xRot);
            var angles = local.getEulerAnglesZYX(new org.joml.Vector3f());
            part.setPos(local.m30(), local.m31(), local.m32());
            part.setRotation(angles.x, angles.y, angles.z);
        });
    }

    private static Matrix4f offset(ModelPart part) {
        PoseStack pose = new PoseStack();
        Recoil.draw(part, pose);
        return pose.last().pose();
    }

    @org.junit.Test
    public void forelimbsInLegGroupsStayPlanted() {
        var root = part(0, 0, 0);
        var group = part(0, 12, 0);
        tree.get(root).put("body", part(0, 8, 0));
        tree.get(root).put("frontLegs", group);
        tree.get(group).put("leftArm", part(3, 0, -5));
        tree.get(group).put("right_arm", part(-3, 0, -5));
        tree.get(root).put("leftLeg", part(3, 12, 5));
        tree.get(root).put("rightLeg", part(-3, 12, 5));
        var rig = new Recoil.Rig(root, tree::get);
        org.junit.Assert.assertEquals(4, rig.legs.size());
        var initial = rig.legs.stream().map(Recoil.Joint::frame).toList();
        pose(rig, new Strike(1, 0, 0.5f, 0), Recoil.BODY.peak, 0);
        org.junit.Assert.assertEquals(initial, rig.legs.stream().map(Recoil.Joint::frame).toList());
    }

    @org.junit.Test
    public void playerSkinLayersFollowTheirBaseParts() {
        var root = part(0, 0, 0);
        var parts = tree.get(root);
        parts.put("head", part(0, 0, 0));
        parts.put("hat", part(0, 0, 0));
        parts.put("body", part(0, 0, 0));
        parts.put("jacket", part(0, 0, 0));
        for (int sign : new int[]{-1, 1}) {
            String side = sign < 0 ? "right_" : "left_";
            parts.put(side + "arm", part(sign * 5, 2, 0));
            parts.put(side + "sleeve", part(sign * 5, 2, 0));
            parts.put(side + "leg", part(sign * 2, 12, 0));
        }
        var rig = new Recoil.Rig(root, tree::get);
        var offsets = new IdentityHashMap<ModelPart, Matrix4f>();
        rig.pose(new Strike(1, 0, 0.8f, 0), Recoil.BODY.peak, 30, offsets::put);
        Map.of("body", "jacket", "head", "hat", "left_arm", "left_sleeve", "right_arm", "right_sleeve")
                .forEach((base, layer) -> {
                    var expected = offsets.get(parts.get(base));
                    org.junit.Assert.assertNotNull(base, expected);
                    org.junit.Assert.assertEquals(layer, expected, offsets.get(parts.get(layer)));
                });
    }

    private void check(boolean nested, float yaw) {
        ModelPart root = part(0, 0, 0);
        ModelPart torso = part(0, 0, 0);
        ModelPart head = part(0, 0, 0);
        ModelPart arm = part(5, 2, 0);
        ModelPart other = part(-5, 2, 0);
        ModelPart leg = part(2, 12, 0);
        leg.xRot = 0.2f;
        tree.get(root).put(nested ? "upperTorso" : "body", torso);
        var group = tree.get(nested ? torso : root);
        group.put("head", head);
        group.put("left_arm", arm);
        group.put("armRight", other);
        group.put("leftLeg", leg);
        group.put("right_leg", part(-2, 12, 0));
        var rig = new Recoil.Rig(root, tree::get);
        var before = rig.legs.stream().map(Recoil.Joint::frame).toList();
        pose(rig, new Strike(0, -1, 0.9f, 0), Recoil.BODY.peak, yaw);
        for (int i = 0; i < before.size(); i++) {
            Matrix4f after = rig.legs.get(i).frame();
            if (!after.equals(before.get(i), 0.0001f)) throw new AssertionError("Leg moved");
        }
        if (Math.abs(torso.xRot) + Math.abs(torso.zRot) < 0.49) throw new AssertionError("Weak bend");
        if (Math.abs(arm.yRot - other.yRot) < 0.2) throw new AssertionError("Arms did not spread");
        if (yaw == 0 && Math.abs(torso.z - 6) > 0.001) throw new AssertionError("Wrong pivot");
        if (torso.yScale != 1 || arm.xScale != 1) throw new AssertionError("Scale changed");
    }

    @org.junit.Test
    public void plantedLegsAndArmResponse() {
        for (boolean nested : new boolean[]{false, true}) {
            for (float yaw : new float[]{0, 90, 180, 270}) new RigCheck().check(nested, yaw);
        }
        System.out.println("Passed 8 recoil pose checks");
    }
    @org.junit.Test
    public void fourLeggedSideHitsRollAwayAndKeepFeetPlanted() {
        for (boolean upright : new boolean[]{true, false}) {
            for (int direction : new int[]{-1, 1}) {
                ModelPart root = part(0, 0, 0);
                ModelPart body = part(0, upright ? 6 : 8, 0);
                if (!upright) body.xRot = (float) Math.PI / 2;
                var group = tree.get(root);
                group.put("body", body);
                float depth = upright ? 4 : 6;
                for (int sign : new int[]{-1, 1}) {
                    String side = sign < 0 ? "right" : "left";
                    group.put(side + "_front_leg", part(sign * 2, 18, -depth));
                    group.put(side + "_hind_leg", part(sign * 2, 18, depth));
                }
                var rig = new Recoil.Rig(root, tree::get);
                var before = rig.legs.stream().map(Recoil.Joint::frame).toList();
                pose(rig, new Strike(direction, 0, 0.5f, 0), Recoil.BODY.peak, 0);
                org.junit.Assert.assertEquals(4, rig.legs.size());
                org.junit.Assert.assertEquals(direction * (upright ? 26 : 22), Math.toDegrees(body.zRot), 0.01);
                org.junit.Assert.assertTrue(body.x * direction > 0);
                for (int i = 0; i < before.size(); i++) {
                    org.junit.Assert.assertTrue(rig.legs.get(i).frame().equals(before.get(i), 0.0001f));
                }
            }
        }
    }

    @org.junit.Test
    public void repeatHitKeepsPoseAndVelocity() {
        ModelPart root = part(0,0,0);
        var group = tree.get(root);
        group.put("body", part(0,0,0));
        group.put("head", part(0,0,0));
        group.put("left_arm", part(5,2,0));
        group.put("right_arm", part(-5,2,0));
        group.put("left_leg", part(2,12,0));
        group.put("right_leg", part(-2,12,0));
        var rig = new Recoil.Rig(root, tree::get);
        var initial = rig.joints.stream().map(j -> j.part().storePose()).toList();
        Runnable reset = () -> {
            for (int i = 0; i < initial.size(); i++) rig.joints.get(i).part().loadPose(initial.get(i));
        };
        Strike first = new Strike(0, -1, 0.9f, 0);
        Strike next = new Strike(1, 0, 0.5f, 11).confirmed(11, first);
        pose(rig, first, 11, 0);
        var before = rig.joints.stream().map(Recoil.Joint::frame).toList();
        reset.run();
        pose(rig, next, 0, 0);
        for (int i=0; i<before.size(); i++)
            org.junit.Assert.assertTrue(before.get(i).equals(rig.joints.get(i).frame(), 0.0001f));
        reset.run();
        pose(rig, next, 1, 0);
        // Read the combined rotation in the same XYZ order used to sum the impulses.
        ModelPart body = group.get("body");
        var angles = new Matrix4f().rotationZYX(body.zRot, body.yRot, body.xRot)
                .getEulerAnglesXYZ(new org.joml.Vector3f());
        org.junit.Assert.assertEquals(-30 * Math.PI / 180 * Recoil.BODY.sample(12), angles.x, 0.001);
        org.junit.Assert.assertEquals(20 * Math.PI / 180 * Recoil.BODY.sample(1), angles.z, 0.001);
        org.junit.Assert.assertNull(next.confirmed(35, next).previous());
    }

    @org.junit.Test
    public void multipartHeadMovesAsOneAssembly() {
        for (String name : List.of("head_parts", "headGroup", "neck_parts")) {
            ModelPart root = part(0, 0, 0);
            var group = tree.get(root);
            group.put("body", part(0, 11, 5));
            group.put("left_front_leg", part(4, 14, -10));
            group.put("right_front_leg", part(-4, 14, -10));
            group.put("left_hind_leg", part(4, 14, 7));
            group.put("right_hind_leg", part(-4, 14, 7));
            ModelPart neck = part(0, 4, -12);
            neck.xRot = 0.52f;
            neck.yRot = 0.24f;
            group.put(name, neck);
            var parts = tree.get(neck);
            parts.put("head", part(0, -6, -0.3f));
            parts.put("mane", part(0, 0, 0));
            parts.put("upper_mouth", part(0, 0, 0));
            parts.put("head_saddle", part(0, 0, 0));
            tree.get(parts.get("head")).put("left_ear", part(1, -2, 3));
            var before = parts.values().stream().map(RigCheck::snapshot).toList();
            var rig = new Recoil.Rig(root, tree::get);
            Strike hit = new Strike(1, 0, 0.9f, 0);
            pose(rig, hit, Recoil.BODY.peak, 0);
            org.junit.Assert.assertTrue(Math.abs(neck.x) > 1f);
            org.junit.Assert.assertEquals(before, parts.values().stream().map(RigCheck::snapshot).toList());
        }
    }

    private static List<Float> snapshot(ModelPart p) {
        return List.of(p.x, p.y, p.z, p.xRot, p.yRot, p.zRot, p.xScale, p.yScale, p.zScale);
    }

    @org.junit.Test
    public void sharedModelRestoresAnimatedPose() {
        ModelPart root = part(0, 0, 0);
        ModelPart torso = part(0, 2, 0);
        torso.xScale = 1.15f;
        torso.yRot = 0.15f;
        tree.get(root).put("body", torso);
        tree.get(root).put("left_leg", part(2, 12, 0));
        tree.get(root).put("right_leg", part(-2, 12, 0));
        var original = snapshot(torso);
        var reaction = new Recoil(new Recoil.Rig(root, tree::get), new Strike(1, 0, 1, 0), 4, 0);
        try {
            reaction.apply();
            org.junit.Assert.assertFalse(offset(torso).equals(new Matrix4f(), 0.0001f));
            org.junit.Assert.assertEquals(original, snapshot(torso));
        } finally {
            Recoil.swap(null);
        }
        org.junit.Assert.assertTrue(offset(torso).equals(new Matrix4f(), 0.0001f));
        org.junit.Assert.assertEquals(original, snapshot(torso));
    }

    @org.junit.Test
    public void independentHeadPiecesAndCopiedLayersShareOffsets() {
        var root = part(0, 0, 0);
        var head = part(0, 4, -6);
        var snout = part(0, 6, -9);
        var body = part(0, 8, 0);
        tree.get(root).putAll(Map.of("head", head, "custom_muzzle", snout, "body", body,
                "left_leg", part(2, 12, 0), "right_leg", part(-2, 12, 0)));
        var layer = part(0, 0, 0);
        var hood = part(0, 3, -5);
        var coat = part(0, 8, 0);
        tree.get(layer).putAll(Map.of("head", hood, "body", coat));
        var rig = new Recoil.Rig(root, tree::get, List.of(snout, head));
        var outer = new Recoil.Rig(layer, tree::get);
        var reaction = new Recoil(rig, new Strike(1, 0, 1, 0), 4, 0);
        try {
            reaction.apply();
            reaction.link(rig, outer);
            hood.xRot = 0.3f;
            org.junit.Assert.assertFalse(offset(head).equals(new Matrix4f(), 0.0001f));
            org.junit.Assert.assertTrue(offset(head).equals(offset(snout), 0.0001f));
            org.junit.Assert.assertTrue(offset(head).equals(offset(hood), 0.0001f));
            org.junit.Assert.assertTrue(offset(body).equals(offset(coat), 0.0001f));
            org.junit.Assert.assertEquals(0.3f, hood.xRot, 0f);
        } finally {
            Recoil.swap(null);
        }
        org.junit.Assert.assertTrue(offset(hood).equals(new Matrix4f(), 0.0001f));
    }

    // Unit tests run without the mixin accessor, so inspect the baked model directly.
    @SuppressWarnings("unchecked")
    private static Map<String, ModelPart> children(ModelPart part) {
        try {
            var field = ModelPart.class.getDeclaredField("children");
            field.setAccessible(true);
            return (Map<String, ModelPart>) field.get(part);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    @org.junit.Test
    public void snowGolemBendsAboveBase() {
        var root = net.minecraft.client.model.SnowGolemModel.createBodyLayer().bakeRoot();
        var rig = new Recoil.Rig(root, RigCheck::children);
        var base = snapshot(root.getChild("lower_body"));
        var head = snapshot(root.getChild("head"));
        var arm = snapshot(root.getChild("left_arm"));
        pose(rig, new Strike(1, 0, 0.5f, 0), Recoil.BODY.peak, 0);
        org.junit.Assert.assertEquals(base, snapshot(root.getChild("lower_body")));
        org.junit.Assert.assertNotEquals(head, snapshot(root.getChild("head")));
        org.junit.Assert.assertNotEquals(arm, snapshot(root.getChild("left_arm")));
        org.junit.Assert.assertTrue(root.getChild("upper_body").zRot > 0.3f);
    }

    @org.junit.Test
    public void beesAndBothSlimeLayersRockTogether() {
        for (var layer : List.of(
                net.minecraft.client.model.BeeModel.createBodyLayer(),
                net.minecraft.client.model.SlimeModel.createInnerBodyLayer(),
                net.minecraft.client.model.SlimeModel.createOuterBodyLayer())) {
            org.junit.Assert.assertFalse(new Recoil.Rig(layer.bakeRoot(), RigCheck::children).articulated());
        }
        var first = new Strike(1, 0, 0.5f, 0);
        var next = new Strike(0, -1, 0.5f, 11).confirmed(11, first);
        var top = new org.joml.Vector3f(0, 1, 0);
        Recoil.wholeBody(first, Recoil.BODY.peak, 1, 1).transformPosition(top);
        org.junit.Assert.assertTrue(top.x > 0.25f);
        org.junit.Assert.assertTrue(Recoil.wholeBody(first, 11, 1, 1)
                .equals(Recoil.wholeBody(next, 0, 1, 1), 0.0001f));
        org.junit.Assert.assertTrue(Recoil.wholeBody(next, 24, 1, 1).equals(new Matrix4f(), 0.0001f));
    }
}
