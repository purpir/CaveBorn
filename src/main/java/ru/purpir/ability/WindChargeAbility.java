package ru.purpir.ability;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.AbstractWindChargeEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.Caveborn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class WindChargeAbility {
    // Match the trident's blast volume scaling.
    public static final float THREE_TNT = (float) (4.0 * Math.cbrt(3.0));
    public static final float FIVE_TNT = (float) (4.0 * Math.cbrt(5.0));
    public static final AttachmentType<Integer> RANK = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "wind_charge_rank"), builder -> builder.persistent(Codec.intRange(0, 3)));
    // Previous hits followed by the current homing target.
    private static final AttachmentType<List<UUID>> CHAIN = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "wind_charge_chain"), builder -> builder.persistent(Uuids.CODEC.listOf()));
    private static final AttachmentType<Pull> PULL = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "wind_charge_pull"));
    private static final int CHAIN_RADIUS = 15;
    private static final int PULL_RADIUS = 5;

    private WindChargeAbility() {}

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (ServerPlayerEntity player : world.getPlayers()) {
                Pull pull = player.getAttached(PULL);
                if (pull != null) tickPull(world, player, pull);
            }
        });
    }

    public static void explode(ServerWorld world, Entity owner, Vec3d pos, int rank) {
        // The TNT blast excludes its source. The projectile still produces the vanilla gust.
        world.createExplosion(owner, pos.x, pos.y, pos.z, rank == 1 ? THREE_TNT : FIVE_TNT, World.ExplosionSourceType.TNT);
        if (rank < 2 || !(owner instanceof ServerPlayerEntity player) || player.getAbilities().flying) return;

        double strength = 1.0 - player.getEntityPos().distanceTo(pos) / 2.4;
        if (strength <= 0) return;
        player.addVelocity(player.getEyePos().subtract(pos).normalize().multiply(strength));
        player.velocityModified = true;
        List<LivingEntity> targets = world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(PULL_RADIUS),
            target -> eligible(target, player) && target.squaredDistanceTo(player) <= PULL_RADIUS * PULL_RADIUS);
        if (!targets.isEmpty()) player.setAttached(PULL, new Pull(world, world.getTime(), targets));
    }

    private static boolean eligible(LivingEntity target, Entity owner) {
        return target != owner && target.isAlive() && !target.isSpectator() && !target.isInCreativeMode();
    }

    private static void tickPull(ServerWorld world, ServerPlayerEntity player, Pull pull) {
        long elapsed = world.getTime() - pull.start;
        if (world != pull.world || !player.isAlive() || player.isSpectator() || player.isTouchingWater()
                || player.getAbilities().flying || elapsed > 100 || player.isOnGround() && elapsed > 2) {
            player.removeAttached(PULL);
            return;
        }

        // Keep pulling the original group as the player rises beyond the initial radius.
        for (LivingEntity target : pull.targets) {
            if (target.getEntityWorld() != world || !eligible(target, player) || target.squaredDistanceTo(player) > 32 * 32) continue;
            Vec3d delta = player.getEntityPos().add(0, -target.getHeight() - 0.3, 0).subtract(target.getEntityPos());
            target.setVelocity(delta.multiply(Math.min(0.25, 0.75 / Math.max(0.01, delta.length()))));
            target.velocityModified = true;
        }
    }

    public static boolean canHit(AbstractWindChargeEntity charge, Entity entity) {
        List<UUID> chain = charge.getAttached(CHAIN);
        return chain == null || chain.getLast().equals(entity.getUuid());
    }

    public static void chainHit(ServerWorld world, AbstractWindChargeEntity charge, LivingEntity hit) {
        List<UUID> hits = charge.getAttachedOrElse(CHAIN, List.of(hit.getUuid()));
        if (hits.size() < 3) {
            Entity owner = charge.getOwner();
            LivingEntity next = world.getEntitiesByClass(LivingEntity.class, hit.getBoundingBox().expand(CHAIN_RADIUS),
                    target -> eligible(target, owner) && target.canHit() && !hits.contains(target.getUuid())
                        && target.squaredDistanceTo(hit) <= CHAIN_RADIUS * CHAIN_RADIUS)
                .stream().min(Comparator.comparingDouble(target -> target.squaredDistanceTo(hit))).orElse(null);
            if (next != null) {
                List<UUID> chain = new ArrayList<>(hits);
                chain.add(next.getUuid());
                charge.setAttached(CHAIN, List.copyOf(chain));
                steer(charge, next);
                return;
            }
        }
        charge.discard();
    }

    public static void tickChain(ServerWorld world, AbstractWindChargeEntity charge) {
        List<UUID> chain = charge.getAttached(CHAIN);
        if (chain == null) return;
        Entity target = world.getEntity(chain.getLast());
        if (target instanceof LivingEntity living && eligible(living, charge.getOwner())
                && target.squaredDistanceTo(charge) <= 32 * 32) {
            steer(charge, living);
        } else {
            charge.discard();
        }
    }

    private static void steer(AbstractWindChargeEntity charge, LivingEntity target) {
        Vec3d direction = target.getBoundingBox().getCenter().subtract(charge.getEntityPos());
        charge.setVelocity(direction.normalize().multiply(1.5));
        charge.velocityDirty = true;
    }

    private record Pull(ServerWorld world, long start, List<LivingEntity> targets) {}
}
