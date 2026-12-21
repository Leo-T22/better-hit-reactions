package dev.hitsparks;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.Recoil.Role;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** GeckoLib's pivots are absolute model coordinates, in sixteenths of a block. */
public final class GeoRig {
    public interface Renderer {}
    public static final class Scope {
        private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();
        private final Hit hit;
        private Draw draw;

        public Scope(Hit hit) { this.hit = hit; }

        public static Scope swap(Scope next) {
            Scope previous = ACTIVE.get();
            if (next != previous) ACTIVE.set(next);
            return previous;
        }

        public static void model(List<?> roots) {
            Scope scope = ACTIVE.get();
            if (scope != null) scope.draw = scope.hit.draw(roots);
        }

        public static void bone(PoseStack stack, Object bone) {
            Scope scope = ACTIVE.get();
            if (scope != null && scope.draw != null) scope.draw.apply(stack, bone);
        }
    }

    private static final Map<Object, GeoRig> CACHE = new MapMaker().weakKeys().makeMap();
    private final Set<Object> roots = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Object, Joint> joints = new IdentityHashMap<>();
    private final Vector3f hip = new Vector3f();
    private int legs;
    private boolean torso;

    record Joint(Role role, Vector3f pivot) {}

    // Resolve the optional library only on first use of each baked model.
    private static Object read(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static GeoRig discover(Object model) {
        GeoRig rig = new GeoRig();
        try {
            rig.roots.addAll((List<?>)model);
            for (Object root : rig.roots) rig.scan(root);
            rig.finish();
        } catch (ReflectiveOperationException | ClassCastException ignored) {
            rig.joints.clear();
            rig.legs = 0;
        }
        return rig;
    }

    private void scan(Object bone) throws ReflectiveOperationException {
        String name = (String)read(bone, "getName");
        Role role = Recoil.role(name);
        String key = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (key.matches("(left|right|front|back|rear|hind|upper|l|r)*(foot|leg|thigh)(left|right|front|back|rear|hind|l|r)*[0-9]*")) role = Role.LEG;
        if (key.matches("(left|right)secondarm")) role = Role.ARM;
        if (role == Role.TORSO) torso = true;
        if (role == Role.HEAD || role == Role.ARM || role == Role.LEG) {
            Vector3f pivot = new Vector3f((float)read(bone, "getPivotX"), (float)read(bone, "getPivotY"),
                    (float)read(bone, "getPivotZ")).div(16);
            joints.put(bone, new Joint(role, pivot));
            if (role == Role.LEG) {
                hip.add(pivot);
                legs++;
            }
            return; // The entire limb inherits its upper joint, including paws and equipment.
        }
        for (Object child : (List<?>)read(bone, "getChildBones")) scan(child);
    }

    private void finish() {
        if (legs < 2) return;
        Vector3f rear = new Vector3f(hip).div(legs);
        // Some quadrupeds label forelegs as arms. Compare shoulder depth with
        // height above the pelvis so upright arms can still swing independently.
        if (legs == 2) {
            List<Object> forelegs = new ArrayList<>();
            for (var entry : joints.entrySet()) {
                Joint joint = entry.getValue();
                if (joint.role != Role.ARM) continue;
                Vector3f p = joint.pivot;
                if (Math.abs(p.z - rear.z) > Math.max(0.0625f, 1.5f * Math.abs(p.y - rear.y))) {
                    forelegs.add(entry.getKey());
                }
            }
            if (forelegs.size() == 2) for (Object bone : forelegs) {
                Vector3f pivot = joints.get(bone).pivot;
                joints.put(bone, new Joint(Role.LEG, pivot));
                hip.add(pivot);
                legs++;
            }
        }
        hip.div(legs);
    }

    public record Hit(Strike strike, float age, float yaw, float height, float width) {
        public Draw draw(Object model) {
            return new Draw(CACHE.computeIfAbsent(model, GeoRig::discover), this);
        }
    }

    public static final class Draw {
        private final GeoRig rig;
        private final Recoil.Motion motion = new Recoil.Motion();
        private final Matrix4f lean;
        private Matrix4f undo;

        private Draw(GeoRig rig, Hit hit) {
            this.rig = rig;
            if (!rig.torso || rig.legs < 2) {
                float turn = (float)Math.toRadians(180 - hit.yaw);
                lean = new Matrix4f().rotationY(-turn)
                        .mul(Recoil.wholeBody(hit.strike, hit.age, hit.height, hit.width)).rotateY(turn);
                return;
            }
            for (Strike s = hit.strike; s != null; s = s.previous()) {
                float elapsed = hit.age + (hit.strike.tick() - s.tick());
                if (elapsed >= Recoil.DURATION) break;
                motion.add(s, elapsed, hit.yaw, rig.legs > 2, false);
            }
            lean = Recoil.around(rig.hip, rotation(motion.body));
        }

        private Matrix4f rotation(Vector3f angles) {
            // Unlike vanilla models GeckoLib has positive Y pointing up.
            return motion.rotation(new Vector3f(-angles.x, -angles.y, angles.z));
        }

        public void apply(PoseStack stack, Object bone) {
            Joint joint = rig.joints.get(bone);
            boolean root = rig.roots.contains(bone);
            boolean articulated = rig.torso && rig.legs >= 2;
            if (root) {
                undo = null;
                if (articulated && joint != null && joint.role == Role.LEG) return;
                Matrix4f base = stack.last().pose();
                if (Math.abs(base.determinant()) < 1e-8f) return;
                if (articulated) {
                    undo = new Matrix4f(base).mul(new Matrix4f(lean).invert()).mul(new Matrix4f(base).invert());
                }
                stack.mulPose(lean);
            }
            if (!articulated || joint == null) return;
            if (joint.role == Role.LEG) {
                // Cancel just our lean in render space. The animated parent
                // may already have walked, rotated or scaled since the root.
                Matrix4f parent = stack.last().pose();
                if (undo != null && Math.abs(parent.determinant()) >= 1e-8f)
                    stack.mulPose(new Matrix4f(parent).invert().mul(undo).mul(parent));
            } else {
                Vector3f angles = joint.role == Role.HEAD ? motion.head
                        : joint.pivot.x >= rig.hip.x ? motion.left : motion.right;
                stack.mulPose(Recoil.around(joint.pivot, rotation(angles)));
            }
        }
    }
}
