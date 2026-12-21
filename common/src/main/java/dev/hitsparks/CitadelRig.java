package dev.hitsparks;

import java.lang.reflect.Modifier;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;

/** A pose-only mirror of Citadel's named boxes. No geometry or animations are copied. */
public final class CitadelRig {
    public interface Model {
        CitadelRig hitsparks$rig();
    }

    public interface Part {
        void hitsparks$readPose(ModelPart target);
    }

    public interface Box extends Part {
        String hitsparks$name();
        Iterable<?> hitsparks$children();
        void hitsparks$readScale(ModelPart target);
    }

    private final Map<ModelPart, Box> boxes = new IdentityHashMap<>();
    final Recoil.Rig rig;

    public CitadelRig(Object model, Iterable<?> roots) {
        var names = fieldNames(model);
        Map<ModelPart, Map<String, ModelPart>> tree = new IdentityHashMap<>();
        ModelPart root = new ModelPart(List.of(), Map.of());
        Set<Box> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        add(root, roots, tree, names, seen);
        rig = new Recoil.Rig(root, tree::get);
        // Only sample parts used in a joint frame, skipping decorative boxes.
        Set<ModelPart> used = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var joint : rig.joints) includeParents(joint, used);
        for (var leg : rig.legs) includeParents(leg, used);
        boxes.keySet().retainAll(used);
    }

    private static void includeParents(Recoil.Joint joint, Set<ModelPart> used) {
        while (joint != null && used.add(joint.part())) joint = joint.parent();
    }

    // Older Tabula exports sometimes leave boxName blank. Use the model's
    // field name in that case, once per model.
    private static Map<Box, String> fieldNames(Object model) {
        Map<Box, String> names = new IdentityHashMap<>();
        for (Class<?> type = model.getClass(); type != null; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || !Box.class.isAssignableFrom(field.getType())) continue;
                try {
                    if (field.trySetAccessible() && field.get(model) instanceof Box box)
                        names.putIfAbsent(box, field.getName());
                } catch (IllegalAccessException | SecurityException ignored) {
                    // The normal box name can still be used.
                }
            }
        }
        return names;
    }

    private void add(ModelPart parent, Iterable<?> children, Map<ModelPart, Map<String, ModelPart>> tree,
                     Map<Box, String> names, Set<Box> seen) {
        Map<String, ModelPart> parts = new LinkedHashMap<>();
        tree.put(parent, parts);
        for (Object child : children) {
            if (!(child instanceof Box box) || !seen.add(box)) continue;
            String name = box.hitsparks$name();
            if (name == null || name.isBlank()) name = names.getOrDefault(box, "unnamed");
            while (parts.containsKey(name)) name += "_";
            ModelPart part = new ModelPart(List.of(), Map.of());
            parts.put(name, part);
            boxes.put(part, box);
            add(part, box.hitsparks$children(), tree, names, seen);
        }
    }

    void sample() {
        boxes.forEach((part, box) -> {
            box.hitsparks$readPose(part);
            box.hitsparks$readScale(part);
        });
    }

    Box box(ModelPart part) { return boxes.get(part); }
}
