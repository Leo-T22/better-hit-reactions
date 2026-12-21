package dev.hitsparks;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.mixin.PartChildren;
import java.util.*;
import java.util.function.Function;
import java.util.function.BiConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class Recoil {
    private static final Map<Model<?>, Rig> RIGS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final float RAD = (float) Math.PI / 180f;

    public static final int DURATION = 24;

    private Recoil() {}

    public static void apply(Model<?> model, Object state) {
        if (!(state instanceof LivingEntityRenderState living)) return;
        ImpactState impact = (ImpactState) living;
        float age = impact.hitsparks$age();
        Strike hit = impact.hitsparks$strike();
        if (impact.hitsparks$custom() || hit == null || age < 0 || age >= DURATION) return;
        Rig rig = RIGS.computeIfAbsent(model, Recoil::discover);
        rig.pose(hit, age, living.bodyRot);
    }

    private static final ThreadLocal<Map<ModelPart, Matrix4f>> DRAW = new ThreadLocal<>();

    // Resource packs may replace joint values at render time, after setupAnim.
    // Add the recoil in part space without changing the pack's animation data.
    public static Map<ModelPart, Matrix4f> drawOffsets(Model<?> model, Object state) {
        if (!(state instanceof LivingEntityRenderState living)) return null;
        ImpactState impact = (ImpactState) living;
        Strike hit = impact.hitsparks$strike();
        float age = impact.hitsparks$age();
        if (impact.hitsparks$custom() || hit == null || age < 0 || age >= DURATION) return null;
        Rig rig = RIGS.computeIfAbsent(model, Recoil::discover);
        if (!rig.articulated()) return null;
        Map<ModelPart, Matrix4f> offsets = new IdentityHashMap<>();
        rig.pose(hit, age, living.bodyRot, (part, matrix) -> {
            matrix.setTranslation(matrix.m30() / 16, matrix.m31() / 16, matrix.m32() / 16);
            offsets.put(part, matrix);
        });
        return offsets;
    }

    public static Map<ModelPart, Matrix4f> swap(Map<ModelPart, Matrix4f> next) {
        var previous = DRAW.get();
        if (next != previous) DRAW.set(next);
        return previous;
    }

    public static void draw(ModelPart part, PoseStack stack) {
        var offsets = DRAW.get();
        if (offsets == null) return;
        var matrix = offsets.get(part);
        if (matrix != null) stack.mulPose(matrix);
    }

    // Apply once to the complete submission so separate layers share the same pivot.
    public static void rock(Model<?> model, LivingEntityRenderState state, PoseStack pose) {
        ImpactState impact = (ImpactState) state;
        Strike hit = impact.hitsparks$strike();
        if (hit == null) return;
        Rig rig = RIGS.computeIfAbsent(model, Recoil::discover);
        if (!rig.articulated()) {
            pose.mulPose(wholeBody(hit, impact.hitsparks$age(), state.boundingBoxHeight, state.boundingBoxWidth));
        }
    }

    private static Rig discover(Model<?> model) {
        ModelPart part = model.root();
        // A model can expose an EMF wrapper below its named root.
        if (part.getClass().getName().startsWith("traben.entity_model_features.")) {
            try {
                if (part.getClass().getMethod("getRoot").invoke(part) instanceof ModelPart root) part = root;
            } catch (ReflectiveOperationException ignored) {
                // Fall back to the model root if EMF has no public root accessor.
            }
        }
        return new Rig(part);
    }

    public static Matrix4f wholeBody(Strike hit, float age, float height, float width) {
        // This runs before the renderer turns the model into its facing direction.
        // Work directly in world axes, with a low pivot and a little edge clearance.
        Vector3f tilt = new Vector3f();
        for (Strike impulse = hit; impulse != null; impulse = impulse.previous()) {
            float elapsed = age + (hit.tick() - impulse.tick());
            if (elapsed >= DURATION) break;
            float angle = (15f + 14f * impulse.height()) * RAD * BODY.sample(elapsed);
            tilt.add(angle * impulse.z(), 0, -angle * impulse.x());
        }
        float magnitude = tilt.length();
        if (magnitude < 1e-6f) return new Matrix4f();
        tilt.div(magnitude);
        float angle = Math.min(magnitude, 38f * RAD);
        float pivot = height * 0.2f;
        float lift = Math.min(width, height) * 0.35f * (float)Math.sin(angle);
        return new Matrix4f().translation(0, pivot + lift, 0)
                .rotate(angle, tilt.x, 0, tilt.z).translate(0, -pivot, 0);
    }

    enum Role { OTHER, TORSO, HEAD, ARM, LEG }

    static Role role(String name) {
        String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (n.matches("(body|torso|chest|upperbody|uppertorso|spine|trunk|bodymain|mainbody|ribcage)")) return Role.TORSO;
        // A named assembly owns the neck, muzzle and accessories. Stop at its
        // pivot so descendants inherit recoil without getting a second transform.
        if (n.matches("(head|skull|neck|headmain|mainhead|headparts|headgroup|neckparts)[0-9]*")) return Role.HEAD;
        if (n.matches("(left|right|l|r)?(upper)?(arm|shoulder)(left|right|l|r)?[0-9]*")) return Role.ARM;
        if (n.matches("(left|right|front|fore|mid|middle|back|hind|rear|upper|l|r)*(leg|thigh)(left|right|l|r)?[0-9]*")) return Role.LEG;
        return Role.OTHER;
    }

    // Cache topology only. Animated joint positions are sampled again on every draw.
    record Joint(ModelPart part, Role role, Joint parent) {
        Matrix4f frame() {
            Matrix4f m = parent == null ? new Matrix4f() : parent.frame();
            return m.translate(part.x, part.y, part.z).rotateZYX(part.zRot, part.yRot, part.xRot)
                    .scale(part.xScale, part.yScale, part.zScale);
        }

        boolean under(Role ancestor) {
            for (Joint p = parent; p != null; p = p.parent) if (p.role == ancestor) return true;
            return false;
        }
    }

    static final class Rig {
        final List<Joint> joints = new ArrayList<>();
        final List<Joint> legs = new ArrayList<>();
        Joint torso;
        boolean stacked;

        Rig(ModelPart root) {
            this(root, part -> ((PartChildren)(Object)part).hitsparks$children());
        }

        Rig(ModelPart root, Function<ModelPart, Map<String, ModelPart>> children) {
            scan(root, Role.OTHER, null, children, false);
            // A stacked body hinges at the upper section's own animated origin.
            stacked = legs.isEmpty() && root.hasChild("upper_body") && root.hasChild("lower_body");
        }

        boolean articulated() {
            return torso != null && (stacked || legs.size() >= 2);
        }

        private void scan(ModelPart part, Role role, Joint parent, Function<ModelPart, Map<String, ModelPart>> children, boolean legGroup) {
            Joint joint = new Joint(part, role, parent);
            if (role == Role.LEG) {
                legs.add(joint);
                if (joint.under(Role.TORSO)) joints.add(joint);
                return;
            }
            if (role == Role.TORSO && torso == null) torso = joint;
            if (role != Role.OTHER && !joint.under(role)) joints.add(joint);
            if (role == Role.HEAD || role == Role.ARM) return;
            // Some quadruped rigs name the front legs "arms" inside a leg group.
            children.apply(part).forEach((name, child) -> {
                Role kind = role(name);
                if (legGroup && kind == Role.ARM) kind = Role.LEG;
                scan(child, kind, joint, children, name.matches("(?i)(?:front|back|hind|rear)?_?legs"));
            });
        }

        void pose(Strike hit, float age, float yaw) {
            pose(hit, age, yaw, Recoil::transform);
        }

        // Many quadrupeds use arm bones at the front. Only anchor a matching
        // pair whose shoulders are farther forward than they are above the hips.
        private boolean hasForelegs(Vector3f rear) {
            if (legs.size() != 2) return false;
            int count = 0;
            for (Joint joint : joints) {
                if (joint.role != Role.ARM) continue;
                Matrix4f p = joint.frame();
                if (rear.z - p.m32() <= Math.max(1f, 1.5f * Math.abs(p.m31() - rear.y))) return false;
                count++;
            }
            return count == 2;
        }

        void pose(Strike hit, float age, float yaw, BiConsumer<ModelPart, Matrix4f> emit) {
            if (!articulated()) return;
            Vector3f hip = new Vector3f();
            for (Joint leg : legs) hip.add(leg.frame().getTranslation(new Vector3f()));
            if (stacked) torso.frame().getTranslation(hip);
            else hip.div(legs.size());
            boolean forelegs = hasForelegs(hip);
            if (forelegs) {
                hip.mul(2);
                for (Joint joint : joints) if (joint.role == Role.ARM)
                    hip.add(joint.frame().getTranslation(new Vector3f()));
                hip.div(4);
            }
            boolean multi = legs.size() > 2 || forelegs;
            float depth = 0;
            if (multi) for (Joint leg : legs) depth = Math.max(depth, Math.abs(leg.frame().m32() - hip.z));
            boolean upright = multi && hip.y - torso.frame().m31() > 2f * depth;
            Motion motion = new Motion();
            // Superpose impulses in angle space, then pose each joint only once.
            for (Strike impulse = hit; impulse != null; impulse = impulse.previous()) {
                float elapsed = age + (hit.tick() - impulse.tick());
                if (elapsed >= DURATION) break;
                motion.add(impulse, elapsed, yaw, multi, upright);
            }
            Matrix4f lean = around(hip, motion.rotation(motion.body));
            // Descendants first: parent frames must still be in the original animation pose.
            for (int i = joints.size() - 1; i >= 0; i--) {
                Joint joint = joints.get(i);
                Matrix4f parent = joint.parent.frame();
                if (Math.abs(parent.determinant()) < 1e-7f) continue;
                Vector3f pivot = joint.frame().getTranslation(new Vector3f());
                Matrix4f delta = joint.under(Role.TORSO) ? new Matrix4f() : new Matrix4f(lean);
                if (joint.role == Role.LEG || (forelegs && joint.role == Role.ARM)) {
                    if (!joint.under(Role.TORSO)) continue;
                    // Legs parented to a rotating torso need an equal and opposite transform.
                    delta.set(lean).invert();
                } else if (joint.role == Role.HEAD) {
                    delta.mul(around(pivot, motion.rotation(motion.head)));
                } else if (joint.role == Role.ARM) {
                    Vector3f arm = pivot.x >= hip.x ? motion.left : motion.right;
                    delta.mul(around(pivot, motion.rotation(arm)));
                }
                emit.accept(joint.part, new Matrix4f(parent).invert().mul(delta).mul(parent));
            }
        }
    }

    static final class Motion {
        final Vector3f body = new Vector3f(), head = new Vector3f();
        final Vector3f left = new Vector3f(), right = new Vector3f();

        void add(Strike hit, float age, float yaw, boolean multi, boolean upright) {
            double angle = yaw * RAD;
            float forward = (float)(hit.z() * Math.cos(angle) - hit.x() * Math.sin(angle));
            float side = (float)(hit.x() * Math.cos(angle) + hit.z() * Math.sin(angle));
            float power = hit.height() >= 0.75f ? 30f : hit.height() < 0.35f ? 8f : 20f;
            float rollPower = power;
            if (multi) {
                float intensity = hit.height() >= 0.75f ? 1.2f : hit.height() < 0.35f ? 0.65f : 1f;
                power = (upright ? 20f : 12f) * intensity;
                rollPower = (upright ? 26f : 22f) * intensity;
            }
            float chest = BODY.sample(age), neck = HEAD.sample(age);
            body.add(power * RAD * chest * forward, side * rollPower * RAD * 0.32f * (chest - neck),
                    rollPower * RAD * chest * side);
            float kick = power * RAD * (neck * (hit.height() >= 0.75f ? 0.48f : 0.16f)
                    + 0.32f * (neck - chest));
            head.add(kick * forward, -kick * side, 0);
            arm(left, 1, power, side, forward, age, chest);
            arm(right, -1, power, side, forward, age, chest);
        }

        private void arm(Vector3f target, float sign, float power, float side, float forward, float age, float chest) {
            float arm = ARMS.sample(age + 0.5f * sign * side * (1f - age / DURATION));
            float swing = power * RAD * arm * (1f - 0.25f * sign * side);
            float lag = power * RAD * 0.55f * (arm - chest);
            target.add((lag - 0.48f * swing) * forward, -sign * swing * 0.68f, -sign * swing * 0.65f);
        }

        Matrix4f rotation(Vector3f angles) {
            // Leave single hits unchanged and limit stacked bends without a hard stop.
            float length = angles.length();
            float scale = 1f;
            if (length > 35f * RAD) {
                scale = (35f + 15f * (float)Math.tanh((length / RAD - 35f) / 15f)) * RAD / length;
            }
            return new Matrix4f().rotateXYZ(angles.x * scale, angles.y * scale, angles.z * scale);
        }
    }

    // Half-period and delay are in game ticks. Rebound is the fraction of the
    // first peak left at the next, opposite peak. Evaluate at render time so
    // the same hit follows the same path regardless of frame rate.
    static final Spring BODY = new Spring(8f, 0.44f, 0f);
    static final Spring HEAD = new Spring(8.2f, 0.48f, 1f);
    static final Spring ARMS = new Spring(8.4f, 0.52f, 1.75f);

    static final class Spring {
        private final double frequency, damping, gain;
        private final float delay;
        final float peak;

        Spring(float halfPeriod, float rebound, float delay) {
            this.delay = delay;
            frequency = Math.PI / halfPeriod;
            damping = -Math.log(rebound) / halfPeriod;
            double rise = Math.atan2(frequency, damping) / frequency;
            peak = (float) rise + delay;
            gain = Math.exp(damping * rise) / Math.sin(frequency * rise);
        }

        float sample(float age) {
            if (age <= delay || age >= DURATION) return 0f;
            double t = age - delay;
            // Bring displacement and velocity to zero at the end of the independent recoil window.
            float tail = Math.min(1f, (DURATION - age) / 5f);
            return (float)(gain * Math.exp(-damping * t) * Math.sin(frequency * t)
                    * tail * tail * (3f - 2f * tail));
        }
    }

    static Matrix4f around(Vector3f pivot, Matrix4f rotation) {
        return new Matrix4f().translation(pivot).mul(rotation).translate(-pivot.x, -pivot.y, -pivot.z);
    }

    static void transform(ModelPart part, Matrix4f local) {
        local.translate(part.x, part.y, part.z).rotateZYX(part.zRot, part.yRot, part.xRot);
        Vector3f angles = local.getEulerAnglesZYX(new Vector3f());
        part.setPos(local.m30(), local.m31(), local.m32());
        part.setRotation(angles.x, angles.y, angles.z);
    }
}
