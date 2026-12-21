package dev.hitsparks;

import java.util.*;
import com.mojang.blaze3d.vertex.PoseStack;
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
    public void nestedDrawRestoresOuterOffsetsWithoutChangingTheModel() {
        var head = part(2, 3, 4);
        var stack = new PoseStack();
        var previous = Recoil.swap(Map.of(head, new Matrix4f().translation(0.25f, 0, 0)));
        try {
            var outer = Recoil.swap(null);
            try {
                Recoil.draw(head, stack);
                org.junit.Assert.assertEquals(0f, stack.last().pose().m30(), 0f);
            } finally {
                Recoil.swap(outer);
            }
            Recoil.draw(head, stack);
            org.junit.Assert.assertEquals(0.25f, stack.last().pose().m30(), 0f);
            org.junit.Assert.assertEquals(2f, head.x, 0f);
        } finally {
            Recoil.swap(previous);
        }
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
        rig.pose(new Strike(1, 0, 0.5f, 0), Recoil.BODY.peak, 0);
        org.junit.Assert.assertEquals(initial, rig.legs.stream().map(Recoil.Joint::frame).toList());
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
        rig.pose(new Strike(0, -1, 0.9f, 0), Recoil.BODY.peak, yaw);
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
                rig.pose(new Strike(direction, 0, 0.5f, 0), Recoil.BODY.peak, 0);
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
        rig.pose(first, 11, 0);
        var before = rig.joints.stream().map(Recoil.Joint::frame).toList();
        reset.run();
        rig.pose(next, 0, 0);
        for (int i=0; i<before.size(); i++)
            org.junit.Assert.assertTrue(before.get(i).equals(rig.joints.get(i).frame(), 0.0001f));
        reset.run();
        rig.pose(next, 1, 0);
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
            var before = parts.values().stream().map(ModelPart::storePose).toList();
            var rig = new Recoil.Rig(root, tree::get);
            Strike hit = new Strike(1, 0, 0.9f, 0);
            rig.pose(hit, Recoil.BODY.peak, 0);
            org.junit.Assert.assertTrue(Math.abs(neck.x) > 1f);
            org.junit.Assert.assertEquals(before, parts.values().stream().map(ModelPart::storePose).toList());
        }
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
        var root = net.minecraft.client.model.animal.golem.SnowGolemModel.createBodyLayer().bakeRoot();
        var rig = new Recoil.Rig(root, RigCheck::children);
        var base = root.getChild("lower_body").storePose();
        var head = root.getChild("head").storePose();
        var arm = root.getChild("left_arm").storePose();
        rig.pose(new Strike(1, 0, 0.5f, 0), Recoil.BODY.peak, 0);
        org.junit.Assert.assertEquals(base, root.getChild("lower_body").storePose());
        org.junit.Assert.assertNotEquals(head, root.getChild("head").storePose());
        org.junit.Assert.assertNotEquals(arm, root.getChild("left_arm").storePose());
        org.junit.Assert.assertTrue(root.getChild("upper_body").zRot > 0.3f);
    }

    @org.junit.Test
    public void beesAndBothSlimeLayersRockTogether() {
        for (var layer : List.of(
                net.minecraft.client.model.animal.bee.AdultBeeModel.createBodyLayer(),
                net.minecraft.client.model.animal.bee.BabyBeeModel.createBodyLayer(),
                net.minecraft.client.model.monster.slime.SlimeModel.createInnerBodyLayer(),
                net.minecraft.client.model.monster.slime.SlimeModel.createOuterBodyLayer())) {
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
