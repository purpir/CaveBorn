package ru.purpir.world;

import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Sample a widening cone upwind. A gap at either edge or over the top lets some air through. */
final class WindShelter {
    private static final double REACH = 8;

    static float exposure(World world, Vec3d point, float yaw) {
        Vec3d upwind = Vec3d.fromPolar(0, yaw).multiply(-REACH);
        float center = shade(world, point, upwind.add(0, 0.24, 0));
        // A parallel wall may clip a side ray, but cannot block a clear incoming stream.
        if (center == 0) return 1;
        float top = shade(world, point, upwind.add(0, 2.2, 0));
        Vec3d side = new Vec3d(-upwind.z * 0.42, 0, upwind.x * 0.42);
        Vec3d rising = upwind.add(0, 0.9, 0);
        float left = shade(world, point, rising.add(side));
        float right = shade(world, point, rising.subtract(side));
        return 1 - (2 * center + top + left + right) / 5;
    }

    private static float shade(World world, Vec3d start, Vec3d direction) {
        Vec3d end = start.add(direction);
        Vec3d hit = BlockView.raycast(start, end, world, (level, pos) -> {
            // Never request a chunk just to simulate wind at the edge of loaded terrain.
            if (!level.isChunkLoaded(pos)) return end;
            var state = level.getBlockState(pos);
            if (state.isAir() || state.isIn(BlockTags.LEAVES)) return null;
            var shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) return null;
            var contact = shape.raycast(start, end, pos);
            return contact == null ? null : contact.getPos();
        }, level -> end);
        if (hit == end) return 0;
        double distance = hit.distanceTo(start);
        double t = Math.clamp((distance - 1.5) / (REACH - 1.5), 0, 1);
        return (float)(1 - t * t * (3 - 2 * t));
    }
}
