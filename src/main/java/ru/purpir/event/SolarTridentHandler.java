package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.Caveborn;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class SolarTridentHandler {
    private static final double STEAM_RADIUS = 2.5;
    private static final int IMPACT_COOLDOWN = 60 * 20;
    // Scale one blast to the approximate volume of ten TNT blasts.
    private static final float IMPACT_POWER = (float) (4.0 * Math.cbrt(10.0));
    private static final AttachmentType<Long> IMPACT_READY = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "trident_impact_ready"), builder -> builder.persistent(Codec.LONG).copyOnDeath());
    private static final AttachmentType<Pull> PULL = AttachmentRegistry.create(Identifier.of(Caveborn.MOD_ID, "trident_pull"));
    private static final AttachmentType<Long> SAFE_LANDING = AttachmentRegistry.create(Identifier.of(Caveborn.MOD_ID, "trident_landing"));

    private SolarTridentHandler() {}

    public static void clearCooldown(ServerPlayerEntity player) {
        player.removeAttached(IMPACT_READY);
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (ServerPlayerEntity player : world.getPlayers()) {
                Pull pull = player.getAttached(PULL);
                if (pull != null) {
                    tickPull(world, player, pull);
                }
                Long landing = player.getAttached(SAFE_LANDING);
                if (landing != null) {
                    player.fallDistance = 0;
                    if (player.isOnGround() || player.isTouchingWater() || world.getTime() >= landing) {
                        player.removeAttached(SAFE_LANDING);
                    }
                }
            }
        });
    }

    private static boolean aquatic(LivingEntity target) {
        return target.getType().isIn(EntityTypeTags.AQUATIC) || target.getType() == EntityType.DROWNED;
    }

    public static float bonusDamage(LivingEntity target, int rank) {
        if (rank == 0) {
            return aquatic(target) ? 3.0F : 0.0F;
        }
        return aquatic(target) || target.isTouchingWaterOrRain() ? 8.0F : 5.0F;
    }

    public static void onHit(ServerWorld world, TridentEntity trident, LivingEntity target, int rank, boolean offhand) {
        Entity owner = trident.getOwner();
        boolean impact = rank == 3 && offhand && target instanceof MobEntity mob
            && owner instanceof ServerPlayerEntity player && startImpact(world, player, mob);

        if (target.isTouchingWaterOrRain()) {
            steamBurst(world, trident, target, rank >= 2);
        } else {
            target.setOnFireFor(5.0F);
            if (rank > 0 && !aquatic(target)) {
                LightningEntity lightning = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
                if (lightning != null) {
                    lightning.refreshPositionAfterTeleport(target.getEntityPos());
                    if (owner instanceof ServerPlayerEntity player) {
                        lightning.setChanneler(player);
                    }
                    // Do not ignite the meeting point or strike the incoming player.
                    lightning.setCosmetic(impact);
                    world.spawnEntity(lightning);
                }
            }
        }
        if (rank >= 2 && !impact && owner != null && target.isAlive()) {
            Vec3d direction = owner.getEntityPos().subtract(target.getEntityPos()).normalize();
            target.setVelocity(direction.multiply(0.55).add(0, 0.16, 0));
            target.velocityModified = true;
        }
    }

    private static void steamBurst(ServerWorld world, TridentEntity trident, LivingEntity first, boolean chain) {
        // A trident stops colliding with entities after its first hit. Keep the queue local to that throw.
        ArrayDeque<LivingEntity> pending = new ArrayDeque<>();
        Set<LivingEntity> triggered = new HashSet<>();
        pending.add(first);
        triggered.add(first);
        Entity owner = trident.getOwner();
        DamageSource damage = world.getDamageSources().trident(trident, owner);
        while (!pending.isEmpty()) {
            LivingEntity source = pending.removeFirst();
            Vec3d pos = source.getEntityPos();
            Vec3d center = pos.add(0, source.getHeight() * 0.5, 0);
            world.spawnParticles(ParticleTypes.CLOUD, center.x, center.y, center.z, 36, 1, 0.6, 1, 0.08);
            Box area = Box.of(pos, STEAM_RADIUS * 2, STEAM_RADIUS * 2, STEAM_RADIUS * 2);
            for (LivingEntity nearby : world.getEntitiesByClass(LivingEntity.class, area,
                    entity -> entity.isAlive() && !entity.isSpectator() && entity != owner)) {
                Vec3d delta = nearby.getEntityPos().subtract(pos);
                if (delta.lengthSquared() > STEAM_RADIUS * STEAM_RADIUS) {
                    continue;
                }
                boolean fresh = triggered.add(nearby);
                if (chain && fresh) {
                    pending.addLast(nearby);
                }
                if (nearby != source) {
                    // Each overlapping burst deals damage, but each mob emits only once.
                    if (chain) {
                        nearby.timeUntilRegen = 0;
                    }
                    nearby.damage(world, damage, 4.0F);
                }
                if (fresh || (source == first && nearby == first && !chain)) {
                    Vec3d away = delta.lengthSquared() < 0.001 ? trident.getVelocity() : delta;
                    nearby.addVelocity(away.normalize().multiply(0.65).add(0, 0.25, 0));
                    nearby.velocityModified = true;
                }
            }
        }
    }

    public static void grapple(ServerPlayerEntity player, BlockHitResult hit) {
        ServerWorld world = player.getEntityWorld();
        Direction face = hit.getSide();
        double offsetY = face == Direction.UP ? 0.05 : face == Direction.DOWN ? -player.getHeight() - 0.05 : -0.5;
        Vec3d point = hit.getPos().add(face.getOffsetX() * 0.45, offsetY, face.getOffsetZ() * 0.45);
        startPull(world, player, point, null);
    }

    private static boolean startImpact(ServerWorld world, ServerPlayerEntity player, MobEntity target) {
        long remaining = SolarArmor.remaining(player, player.getAttachedOrElse(IMPACT_READY, 0L), IMPACT_COOLDOWN);
        if (remaining > 0) {
            player.sendMessage(Text.translatable("message.caveborn.trident.cooldown", (remaining + 19) / 20), true);
            return false;
        }
        Vec3d midpoint = player.getEntityPos().lerp(target.getEntityPos(), 0.5);
        // Leave headroom for both participants, even under a low cave ceiling.
        double width = Math.max(player.getWidth(), target.getWidth());
        double height = Math.max(player.getHeight(), target.getHeight());
        Box space = Box.of(midpoint.add(0, height / 2, 0), width, height, width);
        Vec3d lift = Entity.adjustMovementForCollisions(player, new Vec3d(0, 2.5, 0), space, world, List.of());
        startPull(world, player, midpoint.add(lift), target);
        return true;
    }

    private static void startPull(ServerWorld world, ServerPlayerEntity player, Vec3d point, MobEntity target) {
        double distance = point.distanceTo(player.getEntityPos());
        int duration = (int) Math.ceil(distance / 1.8) + 12;
        player.setAttached(PULL, new Pull(world, point, target, world.getTime() + duration));
    }

    private static void tickPull(ServerWorld world, ServerPlayerEntity player, Pull pull) {
        if (world != pull.world || !player.isAlive() || player.isSpectator() || world.getTime() > pull.deadline) {
            player.removeAttached(PULL);
            return;
        }

        boolean arrived = moveToward(player, pull.point);
        MobEntity target = pull.target;
        if (target != null && target.isAlive() && target.getEntityWorld() == world) {
            arrived &= moveToward(target, pull.point);
        }
        if (!arrived) {
            return;
        }

        player.removeAttached(PULL);
        player.setAttached(SAFE_LANDING, world.getTime() + 100);
        if (target != null) {
            player.setAttached(IMPACT_READY, world.getTime() + IMPACT_COOLDOWN);
            Vec3d center = pull.point;
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 90, 1, 1, 1, 0.5);
            // Vanilla excludes the explosion's source from both damage and knockback.
            world.createExplosion(player, center.x, center.y, center.z, IMPACT_POWER, World.ExplosionSourceType.TNT);
        }
    }

    private static boolean moveToward(LivingEntity entity, Vec3d point) {
        Vec3d delta = point.subtract(entity.getEntityPos());
        double distance = delta.length();
        boolean arrived = distance < 0.85;
        Vec3d velocity = arrived ? Vec3d.ZERO : delta.multiply(Math.min(0.75, 2.4 / distance));
        entity.fallDistance = 0;
        if (entity instanceof ServerPlayerEntity player) {
            player.setVelocity(velocity);
            player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
        } else {
            // Some mobs (including those with NoAI) ignore velocity during their tick.
            entity.setVelocity(Vec3d.ZERO);
            entity.move(MovementType.SELF, velocity);
        }
        return arrived;
    }

    private record Pull(ServerWorld world, Vec3d point, MobEntity target, long deadline) {}
}
