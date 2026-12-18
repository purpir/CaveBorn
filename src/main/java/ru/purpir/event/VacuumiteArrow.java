package ru.purpir.event;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class VacuumiteArrow {
    private static final double RANGE = 12.0;
    private static final double MIN_ALIGNMENT = Math.cos(Math.toRadians(25));

    private VacuumiteArrow() {}

    public static void steer(PersistentProjectileEntity arrow) {
        if (!(arrow.getEntityWorld() instanceof ServerWorld world) || arrow.age >= 40
                || !(arrow.getOwner() instanceof ServerPlayerEntity player)) return;
        Vec3d velocity = arrow.getVelocity();
        double speed = velocity.length();
        if (speed < 0.1) return;

        Vec3d origin = arrow.getEntityPos();
        Vec3d forward = velocity.normalize();
        Vec3d aim = null;
        double nearest = RANGE * RANGE;
        for (LivingEntity mob : world.getEntitiesByClass(LivingEntity.class, arrow.getBoundingBox().expand(RANGE),
                e -> e.isAlive() && BladeDanceHandler.hostile(player, e) && BladeDanceHandler.eligible(player, e))) {
            Vec3d center = mob.getBoundingBox().getCenter();
            Vec3d offset = center.subtract(origin);
            double distance = offset.lengthSquared();
            if (distance > nearest) continue;
            Vec3d direction = offset.normalize();
            if (forward.dotProduct(direction) < MIN_ALIGNMENT) continue;
            if (world.raycast(new RaycastContext(origin, center, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, arrow)).getType() != HitResult.Type.MISS) continue;
            nearest = distance;
            aim = direction;
        }
        if (aim == null) return;

        // Smooth turns at range, then close the remaining gap on the last tick of flight.
        double turn = Math.min(1.0, 0.35 + speed / Math.sqrt(nearest));
        arrow.setVelocity(forward.lerp(aim, turn).normalize().multiply(speed));
        arrow.velocityModified = true;
    }
}
