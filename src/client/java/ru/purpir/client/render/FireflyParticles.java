package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.light.ChunkLightingView;
import ru.purpir.entity.CaveFireflyEntity;

import java.util.Set;

public final class FireflyParticles {
    public interface Emitter {
        Set<BillboardParticle> caveborn$lights();
        void caveborn$updateLight(BlockPos pos);
    }

    public interface Lighting extends ChunkLightingView {
        int LEVEL = 10;
        void caveborn$moveLight(BlockPos from, BlockPos to);
    }

    public interface Light {
        Vec3d caveborn$visiblePosition(float tick);
    }

    // Only associate particles created synchronously by this swarm, never ambient bush particles.
    private static final ThreadLocal<Emitter> SOURCE = new ThreadLocal<>();

    public static void collect(Emitter emitter, Runnable spawn) {
        SOURCE.set(emitter);
        try {
            spawn.run();
        } finally {
            SOURCE.remove();
        }
    }

    public static boolean record(BillboardParticle particle) {
        Emitter source = SOURCE.get();
        return source != null && source.caveborn$lights().add(particle);
    }

    public static void register() {
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof Emitter emitter) {
                emitter.caveborn$updateLight(null);
                emitter.caveborn$lights().forEach(Particle::markDead);
            }
        });
    }

    public static HitResult targetGlow(PlayerEntity player, HitResult original, float tick) {
        Vec3d eye = player.getCameraPosVec(tick);
        double reach = player.getEntityInteractionRange();
        Vec3d end = eye.add(player.getRotationVec(tick).multiply(reach));
        double nearest = Math.min(reach * reach, eye.squaredDistanceTo(original.getPos()));
        HitResult target = original;
        for (var swarm : player.getEntityWorld().getEntitiesByClass(CaveFireflyEntity.class,
                player.getBoundingBox().expand(reach + 0.5),
                e -> e.isAlive() && player.canInteractWithEntity(e, 0.5) && player.canSee(e))) {
            for (var particle : ((Emitter) swarm).caveborn$lights()) {
                Vec3d point = ((Light) particle).caveborn$visiblePosition(tick);
                if (point == null) continue;
                double distance = eye.squaredDistanceTo(point);
                double size = Math.max(0.24, particle.getSize(tick) * 2);
                if (distance < nearest && Box.of(point, size, size, size).raycast(eye, end).isPresent()) {
                    nearest = distance;
                    target = new EntityHitResult(swarm, point);
                }
            }
        }
        return target;
    }
}
