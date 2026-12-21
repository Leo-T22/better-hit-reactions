package dev.hitsparks;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hitsparks.mixin.BodyParts;
import dev.hitsparks.mixin.PartChildren;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class Recoil {
    private static final Map<EntityModel<?>, Rig> RIGS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final float RAD = (float) Math.PI / 180f;

    public static final int DURATION = 24;

    private final Rig rig;
    private final Strike hit;
    private final float age, yaw;
    private static final ThreadLocal<Recoil> ACTIVE = new ThreadLocal<>();
    private final Map<Object, Matrix4f> offsets = new IdentityHashMap<>();
    private final CitadelRig citadel;

    Recoil(Rig rig, Strike hit, float age, float yaw) {
        this(rig, hit, age, yaw, null);
    }

    Recoil(Rig rig, Strike hit, float age, float yaw, CitadelRig citadel) {
        this.citadel = citadel;
        this.rig = rig;
        this.hit = hit;
        this.age = age;
        this.yaw = yaw;
    }

    private static Rig discover(EntityModel<?> model) {
        if (model instanceof HierarchicalModel<?> tree) return new Rig(tree.root());
        if (model instanceof BodyParts list) {
            for (ModelPart part : list.hitsparks$bodyParts()) {
                ModelPart root = modelRoot(part);
                return new Rig(root, Recoil::children, list.hitsparks$headParts());
            }
        }
        return null;
    }

    // EMF builds its wrapper tree after ModelPart construction. Its public root
    // exposes the named model parts even when vanilla parent links are missing.
    private static ModelPart modelRoot(ModelPart part) {
        if (part.getClass().getName().startsWith("traben.entity_model_features.")) {
            try {
                if (part.getClass().getMethod("getRoot").invoke(part) instanceof ModelPart root) return root;
            } catch (ReflectiveOperationException ignored) {
                // Older EMF versions can still use the normal parent walk.
            }
        }
        ModelPart root = part;
        ModelPart parent;
        while ((parent = ((ParentPart)(Object)root).hitsparks$parent()) != null) root = parent;
        return root;
    }

    public static Recoil begin(EntityModel<?> model, PoseStack pose, Strike hit, float age,
                               float yaw, float height, float width) {
        if (age < 0 || age >= DURATION) return null;
        CitadelRig citadel = model instanceof CitadelRig.Model boxes ? boxes.hitsparks$rig() : null;
        Rig rig = citadel == null ? RIGS.computeIfAbsent(model, Recoil::discover) : citadel.rig;
        if (rig == null || !rig.articulated()) {
            pose.mulPose(wholeBody(hit, age, height, width));
            return null;
        }
        return new Recoil(rig, hit, age, yaw, citadel);
    }

    private static Map<String, ModelPart> children(ModelPart part) {
        return ((PartChildren)(Object)part).hitsparks$children();
    }

    public static Recoil swap(Recoil next) {
        var previous = ACTIVE.get();
        if (next != previous) ACTIVE.set(next);
        return previous;
    }

    // A MobRenderer can override render() and never call LivingEntityRenderer.
    // Defer reading its boxes until the first draw, after its own setupAnim.
    public static Recoil pending(CitadelRig.Model model, Strike hit, float age, float yaw) {
        CitadelRig adapter = model.hitsparks$rig();
        return adapter.rig.articulated() ? new Recoil(adapter.rig, hit, age, yaw, adapter) : null;
    }

    // Keep vanilla poses untouched. ModelPart translates in blocks, rigs use pixels.
    public void apply() {
        if (citadel != null) citadel.sample();
        rig.pose(hit, age, yaw, (part, delta) -> {
            delta.setTranslation(delta.m30() / 16, delta.m31() / 16, delta.m32() / 16);
            offsets.put(citadel == null ? part : citadel.box(part), delta);
        });
        swap(this);
    }

    public static void draw(Object part, PoseStack pose) {
        Recoil current = ACTIVE.get();
        if (current == null) return;
        if (current.citadel != null && current.offsets.isEmpty() && part instanceof CitadelRig.Box)
            current.apply();
        Matrix4f matrix = current.offsets.get(part);
        if (matrix != null) pose.mulPose(matrix);
    }

    // Layer models often run their own setupAnim after copying the parent model.
    // Match by full part path and reuse the parent's delta, never its absolute pose.
    public static void copyLayer(EntityModel<?> source, EntityModel<?> layer) {
        Recoil current = ACTIVE.get();
        if (current == null || source == layer) return;
        Rig from = RIGS.get(source);
        if (from == null || from.torso == null || !current.offsets.containsKey(from.torso.part)) return;
        Rig to = RIGS.computeIfAbsent(layer, Recoil::discover);
        if (to != null) current.link(from, to);
    }

    void link(Rig from, Rig to) {
        from.paths.forEach((path, part) -> {
            Matrix4f delta = offsets.get(part);
            ModelPart target = to.paths.get(path);
            if (delta != null && target != null) offsets.put(target, delta);
        });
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
        if (n.matches("(body|jacket|torso|chest|upperbody|uppertorso|spine|trunk|bodymain|mainbody|ribcage)")) return Role.TORSO;
        // A named assembly owns the neck, muzzle and accessories. Stop at its
        // pivot so descendants inherit recoil without getting a second transform.
        if (n.matches("(head|hat|skull|neck|headmain|mainhead|headparts|headgroup|neckparts)[0-9]*")) return Role.HEAD;
        if (n.matches("(left|right|l|r)?(upper)?(arm|sleeve|shoulder)(left|right|l|r)?[0-9]*")) return Role.ARM;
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
        final Map<String, ModelPart> paths = new HashMap<>();
        final Set<ModelPart> headGroup = Collections.newSetFromMap(new IdentityHashMap<>());
        Joint torso, head;
        boolean stacked;

        Rig(ModelPart root) {
            this(root, Recoil::children);
        }

        Rig(ModelPart root, Function<ModelPart, Map<String, ModelPart>> children) {
            this(root, children, List.of());
        }

        Rig(ModelPart root, Function<ModelPart, Map<String, ModelPart>> children, Iterable<ModelPart> heads) {
            heads.forEach(headGroup::add);
            scan(root, Role.OTHER, null, children, "");
            // A stacked body hinges at the upper section's own animated origin.
            stacked = legs.isEmpty() && root.hasChild("upper_body") && root.hasChild("lower_body");
        }

        boolean articulated() {
            return torso != null && (stacked || legs.size() >= 2);
        }

        private void scan(ModelPart part, Role role, Joint parent, Function<ModelPart, Map<String, ModelPart>> children, String path) {
            paths.put(path, part);
            boolean namedHead = role == Role.HEAD;
            if (headGroup.contains(part)) role = Role.HEAD;
            Joint joint = new Joint(part, role, parent);
            if (headGroup.contains(part) && (head == null || namedHead)) head = joint;
            if (role == Role.LEG) {
                legs.add(joint);
                if (joint.under(Role.TORSO)) joints.add(joint);
                return;
            }
            if (role == Role.TORSO && torso == null) torso = joint;
            if (role != Role.OTHER && !joint.under(role)) joints.add(joint);
            if (role == Role.HEAD || role == Role.ARM) return;
            // Some quadruped rigs name the front legs "arms" inside a leg group.
            boolean legGroup = path.matches("(?i).*/(?:front|back|hind|rear)?_?legs");
            children.apply(part).forEach((name, child) -> {
                Role kind = role(name);
                if (legGroup && kind == Role.ARM) kind = Role.LEG;
                scan(child, kind, joint, children, path + "/" + name);
            });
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
            // Separate head pieces must turn around one common animated pivot.
            Vector3f headPivot = head == null ? null : head.frame().getTranslation(new Vector3f());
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
                    Vector3f center = headGroup.contains(joint.part) ? headPivot : pivot;
                    delta.mul(around(center, motion.rotation(motion.head)));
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
}
