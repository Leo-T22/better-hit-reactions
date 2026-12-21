package dev.hitsparks;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.junit.Test;
import static org.junit.Assert.*;

public class GeoRigTest {
    public record Bone(String name, float pivotX, float pivotY, float pivotZ, Bone... children) {
        public String getName() { return name; }
        public float getPivotX() { return pivotX; }
        public float getPivotY() { return pivotY; }
        public float getPivotZ() { return pivotZ; }
        public java.util.List<Bone> getChildBones() { return java.util.List.of(children); }
    }

    private GeoRig.Draw pose(Bone... roots) {
        Strike hit = new Strike(1, 0, .8f, 3, new Strike(0, -1, .5f, 0));
        return new GeoRig.Hit(hit, 4, 20, 2, 1).draw(java.util.List.of(roots));
    }

    @Test public void movingQuadrupedKeepsItsAnimatedPaws() {
        var front = new Bone("left_arm", 2, 4, -5);
        var rear = new Bone("right_leg", -2, 4, 5);
        var body = new Bone("body", 0, 4, 5, front, new Bone("right_arm", -2, 4, -5));
        var root = new Bone("main", 0, 0, 0, body, rear, new Bone("left_leg", 2, 4, 5));
        var draw = pose(root);
        for (int i = 0; i < 12; i++) {
            var stack = new PoseStack();
            stack.translate(1, 2, 3);
            stack.mulPose(new Matrix4f().rotateY(.54f).scale(.7f));
            Matrix4f base = new Matrix4f(stack.last().pose());
            draw.apply(stack, root);
            assertFalse(base.equals(stack.last().pose(), .001f));
            stack.pushPose();
            draw.apply(stack, rear);
            assertTrue(base.equals(stack.last().pose(), .00001f));
            stack.popPose();
            var walk = new Matrix4f().translate(0, .1f, 0).rotateX(.1f * i).scale(1.1f, 1, 1);
            stack.mulPose(walk);
            draw.apply(stack, body);
            draw.apply(stack, front);
            assertTrue(base.mul(walk).equals(stack.last().pose(), .00001f));
        }
    }

    @Test public void separateLegRootsStayPutWhileArmsSwing() {
        var leg = new Bone("leg_front_left", 2, 12, 0);
        var arm = new Bone("left_arm", 4, 24, -1);
        var body = new Bone("torso", 0, 12, 0);
        var draw = pose(leg, new Bone("right_leg", -2, 12, 0), body, arm);
        var stack = new PoseStack();
        draw.apply(stack, leg);
        assertTrue(stack.last().pose().equals(new Matrix4f(), .00001f));
        draw.apply(stack, body);
        var armStack = new PoseStack();
        draw.apply(armStack, arm);
        assertFalse(stack.last().pose().equals(armStack.last().pose(), .001f));
    }

    @Test public void leglessModelsTiltOnce() {
        var head = new Bone("head", 0, 4, -3);
        var body = new Bone("body", 0, 4, 0, head);
        var draw = pose(body);
        var stack = new PoseStack();
        draw.apply(stack, body);
        var tilt = new Matrix4f(stack.last().pose());
        assertFalse(tilt.equals(new Matrix4f(), .001f));
        draw.apply(stack, head);
        assertTrue(tilt.equals(stack.last().pose(), .00001f));
    }
}
