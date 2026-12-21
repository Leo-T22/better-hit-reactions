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
        var previous = Recoil.swap(null);
        try {
            for (float pitch : new float[]{0, .3f, -.2f}) {
                body.angle = pitch;
                new Recoil(adapter.rig, new Strike(1, 0, .8f, 0), 4, 0, adapter).apply();
                for (Box foot : body.children) {
                    var stack = new PoseStack();
                    Recoil.draw(body, stack);
                    assertFalse(stack.last().pose().equals(new Matrix4f(), .0001f));
                    var parent = new Matrix4f().translation(0, .75f, 0).rotateX(pitch).scale(1.2f, 1, 1);
                    stack.mulPose(parent);
                    Recoil.draw(foot, stack);
                    assertTrue(stack.last().pose().equals(parent, .0001f));
                }
            }
        } finally {
            Recoil.swap(previous);
        }
    }

    @Test public void overriddenRendererSamplesOnlyWhenItDraws() {
        var adapter = new CitadelRig(this, List.of(body));
        var hit = new Strike(1, 0, .8f, 0);
        var previous = Recoil.swap(Recoil.pending(() -> adapter, hit, 4, 0));
        try {
            body.angle = .25f;
            var stack = new PoseStack();
            Recoil.draw(body, stack);
            assertFalse(stack.last().pose().equals(new Matrix4f(), .0001f));
            var parent = new Matrix4f().translation(0, .75f, 0).rotateX(body.angle).scale(1.2f, 1, 1);
            stack.mulPose(parent);
            Recoil.draw(legRight, stack);
            assertTrue(stack.last().pose().equals(parent, .0001f));
        } finally {
            Recoil.swap(previous);
        }
    }

    @Test public void uprightArmsKeepTheirOwnSwing() {
        var arm = new Box("left_arm", -8, 0);
        var chest = new Box("body", 12, 0, arm, new Box("right_arm", -8, 0),
                new Box("left_leg", 0, 0), new Box("right_leg", 0, 0));
        var adapter = new CitadelRig(this, List.of(chest));
        var previous = Recoil.swap(null);
        try {
            new Recoil(adapter.rig, new Strike(0, 1, .8f, 0), 4, 0, adapter).apply();
            var stack = new PoseStack();
            Recoil.draw(arm, stack);
            assertFalse(stack.last().pose().equals(new Matrix4f(), .0001f));
        } finally {
            Recoil.swap(previous);
        }
    }

    @Test public void recognizesMiddleAndFrontLegs() {
        for (String name : List.of("leftForeLeg", "rightMidLeg", "leftMidBackLeg", "rightMidForeLeg"))
            assertEquals(Recoil.Role.LEG, Recoil.role(name));
    }
}
