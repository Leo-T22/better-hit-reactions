package dev.hitsparks;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

// Only accessed on the client thread. Values never retain the entity or its world.
public record Strike(float x, float z, float height, int tick, Strike previous) {
    public Strike(float x, float z, float height, int tick) {
        this(x, z, height, tick, null);
    }

    // Copy just the live impulses. Render states can still reference older snapshots.
    private static Strike live(Strike hit, int now) {
        if (hit == null || now - hit.tick >= Recoil.DURATION) return null;
        return new Strike(hit.x, hit.z, hit.height, hit.tick, live(hit.previous, now));
    }

    Strike confirmed(int now, Strike last) {
        return new Strike(x, z, height, now, live(last, now));
    }

    public static boolean supports(LivingEntity target) {
        return target instanceof Mob || target instanceof Player;
    }

    private void recordHit(LivingEntity target) {
        active.put(target, confirmed(target.tickCount, active.get(target)));
    }
    // Weak identity keys avoid Entity.hashCode() on previews with no assigned ID.
    private static final Map<LivingEntity, Strike> pending = new MapMaker().weakKeys().makeMap();
    private static final Map<LivingEntity, Strike> active = new MapMaker().weakKeys().makeMap();

    public static void aim(Player player, LivingEntity target) {
        pending.remove(target);
        if (Minecraft.getInstance().hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
            double height = (hit.getLocation().y() - target.getY()) / Math.max(0.01, target.getBbHeight());
            Strike strike = from(target, player.getX(), player.getZ(), (float) Math.clamp(height, 0, 1));
            if (strike != null) pending.put(target, strike);
        }
    }

    private static Strike from(LivingEntity target, double x, double z, float height) {
        double dx = target.getX() - x, dz = target.getZ() - z;
        double length = Math.hypot(dx, dz);
        if (length < 0.001) return null;
        return new Strike((float)(dx / length), (float)(dz / length), height, target.tickCount);
    }

    public static void confirm(LivingEntity target, DamageSource source) {
        var attacker = source.getEntity();
        if (attacker == null) return;
        if (attacker == Minecraft.getInstance().player && source.getDirectEntity() == attacker) {
            Strike aim = pending.remove(target);
            if (aim != null && target.tickCount - aim.tick <= 10) {
                // Start the spring on confirmation, independent of network delay.
                aim.recordHit(target);
                return;
            }
        }
        // No reliable hit height for other attackers or projectiles.
        Strike body = from(target, attacker.getX(), attacker.getZ(), 0.5f);
        if (body != null) body.recordHit(target);
    }

    public static Strike current(LivingEntity target) {
        Strike strike = active.get(target);
        if (strike != null && target.tickCount - strike.tick >= Recoil.DURATION) {
            active.remove(target);
            return null;
        }
        return strike;
    }
}
