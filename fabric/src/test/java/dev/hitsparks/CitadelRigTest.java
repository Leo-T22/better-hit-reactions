package dev.hitsparks;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.junit.Test;
import static org.junit.Assert.*;

public class CitadelRigTest {
    private static class Box implements CitadelRig.Box {
        final String name;
        final float y, z;
        final List<Box> children;
        float angle;

        Box(String name, float y, float z, Box... children) {
            this.name = name;
            this.y = y;
            this.z = z;
            this.children = List.of(children);
        }

        public String hitsparks$name() { return name; }
        public Iterable<?> hitsparks$children() { return children; }
        public void hitsparks$readPose(ModelPart part) {
            part.setPos(0, y, z);
            part.setRotation(angle, 0, 0);
        }
        public void hitsparks$readScale(ModelPart part) { part.xScale = 1.2f; }
    }

    private final Box legLeft = new Box("", 4, 7);
    private final Box legRight = new Box("", 4, 7);
    private final Box armLeft = new Box("", 4, -6);
    private final Box armRight = new Box("", 4, -6);
    private final Box body = new Box("", 12, 0, armLeft, armRight, legLeft, legRight);

    @Test public void unnamedBoxesFollowMovingParentsWithoutMovingFeet() {
        var adapter = new CitadelRig(this, List.of(body));
        assertTrue(adapter.rig.articulated());
        var previous = CitadelRig.swap(null);
        try {
            for (float pitch : new float[]{0, .3f, -.2f}) {
                body.angle = pitch;
                CitadelRig.swap(adapter.begin(new Strike(1, 0, .8f, 0), 4, 0));
                for (Box foot : body.children) {
                    var stack = new PoseStack();
                    CitadelRig.draw(body, stack);
                    assertFalse(stack.last().pose().equals(new Matrix4f(), .0001f));
                    var parent = new Matrix4f().translation(0, .75f, 0).rotateX(pitch).scale(1.2f, 1, 1);
                    stack.mulPose(parent);
                    CitadelRig.draw(foot, stack);
                    assertTrue(stack.last().pose().equals(parent, .0001f));
                }
            }
        } finally {
            CitadelRig.swap(previous);
        }
    }

    @Test public void overriddenRendererSamplesOnlyWhenItDraws() {
        var adapter = new CitadelRig(this, List.of(body));
        var hit = new Strike(1, 0, .8f, 0);
        var previous = CitadelRig.swap(adapter.begin(hit, 4, 0));
        try {
            body.angle = .25f;
            var stack = new PoseStack();
            CitadelRig.draw(body, stack);
            assertFalse(stack.last().pose().equals(new Matrix4f(), .0001f));
            var parent = new Matrix4f().translation(0, .75f, 0).rotateX(body.angle).scale(1.2f, 1, 1);
            stack.mulPose(parent);
            CitadelRig.draw(legRight, stack);
            assertTrue(stack.last().pose().equals(parent, .0001f));
        } finally {
            CitadelRig.swap(previous);
        }
    }

    @Test public void uprightArmsKeepTheirOwnSwing() {
        var arm = new Box("left_arm", -8, 0);
        var chest = new Box("body", 12, 0, arm, new Box("right_arm", -8, 0),
                new Box("left_leg", 0, 0), new Box("right_leg", 0, 0));
        var adapter = new CitadelRig(this, List.of(chest));
        var previous = CitadelRig.swap(null);
        try {
            CitadelRig.swap(adapter.begin(new Strike(0, 1, .8f, 0), 4, 0));
            var stack = new PoseStack();
            CitadelRig.draw(arm, stack);
            assertFalse(stack.last().pose().equals(new Matrix4f(), .0001f));
        } finally {
            CitadelRig.swap(previous);
        }
    }

    @Test public void allEightLegsCancelTheMovingTorso() {
        var legs = new java.util.ArrayList<Box>();
        for (String side : List.of("left", "right")) {
            for (String position : List.of("Fore", "MidFore", "MidBack", "Back"))
                legs.add(new Box(side + position + "Leg", 2, legs.size() % 4 * 2 - 3));
        }
        var shell = new Box("body", 16, 0, legs.toArray(Box[]::new));
        var adapter = new CitadelRig(this, List.of(shell));
        assertEquals(8, adapter.rig.legs.size());
        var previous = CitadelRig.swap(adapter.begin(new Strike(1, 0, .8f, 0), 4, 0));
        try {
            var parent = new Matrix4f().translation(0, 1, 0).scale(1.2f, 1, 1);
            for (Box leg : legs) {
                var stack = new PoseStack();
                CitadelRig.draw(shell, stack);
                stack.mulPose(parent);
                assertFalse(stack.last().pose().equals(parent, .0001f));
                CitadelRig.draw(leg, stack);
                assertTrue(stack.last().pose().equals(parent, .0001f));
            }
        } finally {
            CitadelRig.swap(previous);
        }
    }

    @Test public void leglessModelUsesFallback() {
        var fish = new CitadelRig(this, List.of(new Box("body", 0, 0)));
        assertNull(fish.begin(new Strike(1, 0, .5f, 0), 4, 0));
    }
}
