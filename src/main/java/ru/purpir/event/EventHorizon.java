package ru.purpir.event;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import ru.purpir.Caveborn;
import ru.purpir.config.SolarAbilityConfig;
import ru.purpir.eventaltar.EventAltarHandler;
import ru.purpir.solar.SolarPointBank;

import java.util.List;
import java.util.function.BiPredicate;

/** One stationary field per caster. Only its origin and start time need to cross the network. */
public record EventHorizon(Vec3d center, long start) {
    public static final int DURATION = 160;
    private static final double RANGE = 20;
    private static final double RADIUS = 15;
    private static final float COLLAPSE_DAMAGE = 30;
    private static final String MESSAGE = "ability.caveborn.vacuumite_sword.";
    public static final AttachmentType<EventHorizon> ACTIVE = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "event_horizon"), builder -> builder.syncWith(PacketCodec.tuple(
            Vec3d.PACKET_CODEC, EventHorizon::center, PacketCodecs.VAR_LONG, EventHorizon::start,
            EventHorizon::new), AttachmentSyncPredicate.all()));

    static void register() {
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) ->
            player.removeAttached(ACTIVE));
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (var player : world.getPlayers()) {
                var field = player.getAttached(ACTIVE);
                if (field == null) continue;
                if (!player.isAlive() || player.isSpectator()) {
                    player.removeAttached(ACTIVE);
                } else if (world.getTime() - field.start >= DURATION) {
                    player.removeAttached(ACTIVE);
                    field.collapse(world, player);
                } else {
                    field.pull(world, player);
                }
            }
        });
    }

    static boolean cast(ServerPlayerEntity player, ItemStack stack) {
        if (!SolarAbilityConfig.getInstance().isAbilityEnabled("vacuumite_sword")) {
            player.sendMessage(Text.translatable("ability.caveborn.disabled").formatted(Formatting.RED), true);
            return false;
        }
        if (player.hasAttached(ACTIVE)) {
            player.sendMessage(Text.translatable(MESSAGE + "running").formatted(Formatting.LIGHT_PURPLE), true);
            return false;
        }
        int cost = SolarPointBank.VACUUMITE_SWORD_COST;
        if (SolarPointBank.getPoints(player) < cost) {
            player.sendMessage(Text.translatable(MESSAGE + "points", SolarPointBank.getPoints(player), cost)
                .formatted(Formatting.RED), true);
            return false;
        }
        Vec3d point = aim(player, RANGE, EventHorizon::enemyOf);
        if (point == null) {
            player.sendMessage(Text.translatable(MESSAGE + "aim").formatted(Formatting.YELLOW), true);
            return false;
        }
        if (!SolarPointBank.trySpendPoints(player, cost)) return false;
        ServerWorld world = player.getEntityWorld();
        player.setAttached(ACTIVE, new EventHorizon(point, world.getTime()));
        world.spawnParticles(ParticleTypes.REVERSE_PORTAL, point.x, point.y, point.z, 42, 0.6, 0.6, 0.6, 0.08);
        world.playSound(null, BlockPos.ofFloored(point), SoundEvents.BLOCK_END_PORTAL_SPAWN, SoundCategory.PLAYERS, 0.7f, 1.65f);
        player.sendMessage(Text.translatable(MESSAGE + "active").formatted(Formatting.LIGHT_PURPLE), true);
        EventAltarHandler.onSolarItemUsed(player, stack);
        return true;
    }

    static Vec3d aim(ServerPlayerEntity player, double range, BiPredicate<ServerPlayerEntity, LivingEntity> canTarget) {
        Vec3d eye = player.getEyePos();
        HitResult block = player.raycast(range, 1, false);
        Vec3d ray = block.getPos().subtract(eye);
        var target = ProjectileUtil.raycast(player, eye, block.getPos(), player.getBoundingBox().stretch(ray).expand(1),
            e -> e instanceof LivingEntity living && living.isAlive() && canTarget.test(player, living), ray.lengthSquared());
        if (target != null) return target.getEntity().getBoundingBox().getCenter();
        if (!(block instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        return hit.getPos().add(Vec3d.of(hit.getSide().getVector()).multiply(0.85));
    }

    private static boolean enemyOf(ServerPlayerEntity owner, LivingEntity target) {
        return (target instanceof PlayerEntity || target.getType().getSpawnGroup() == SpawnGroup.MONSTER
            || BladeDanceHandler.hostile(owner, target)) && BladeDanceHandler.eligible(owner, target);
    }

    private boolean affects(ServerWorld world, ServerPlayerEntity owner, LivingEntity target) {
        Vec3d body = target.getBoundingBox().getCenter();
        if (center.squaredDistanceTo(body) > RADIUS * RADIUS || !enemyOf(owner, target)) return false;
        return world.raycast(new RaycastContext(center, body, RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE, target)).getType() == HitResult.Type.MISS;
    }

    private List<LivingEntity> enemies(ServerWorld world, ServerPlayerEntity owner) {
        return world.getEntitiesByClass(LivingEntity.class, Box.of(center, RADIUS * 2, RADIUS * 2, RADIUS * 2),
            entity -> entity.isAlive() && affects(world, owner, entity));
    }

    private void pull(ServerWorld world, ServerPlayerEntity owner) {
        for (var enemy : enemies(world, owner)) {
            Vec3d delta = center.subtract(enemy.getBoundingBox().getCenter());
            // Dampen incoming momentum and slow down near the core to prevent overshooting.
            Vec3d inward = delta.multiply(Math.min(0.23, 0.48 / Math.max(0.01, delta.length())));
            enemy.setVelocity(enemy.getVelocity().multiply(0.48).add(inward));
            enemy.velocityModified = true;
            enemy.fallDistance = 0;
        }
    }

    // Called only for a successful direct melee or blade hit. Damage copies never trigger another attack.
    public static void shareHit(ServerPlayerEntity owner, LivingEntity primary, float damage) {
        var field = owner.getAttached(ACTIVE);
        if (field == null || damage <= 0) return;
        ServerWorld world = owner.getEntityWorld();
        if (world.getTime() - field.start >= DURATION || !field.affects(world, owner, primary)) return;
        var source = field.damageSource(owner);
        for (var enemy : field.enemies(world, owner)) {
            if (enemy != primary && enemy.damage(world, source, damage)) {
                world.spawnParticles(ParticleTypes.WITCH, enemy.getX(), enemy.getBodyY(0.6), enemy.getZ(),
                    3, 0.2, 0.22, 0.2, 0.01);
            }
        }
    }

    private void collapse(ServerWorld world, ServerPlayerEntity owner) {
        var source = damageSource(owner);
        for (var enemy : enemies(world, owner)) enemy.damage(world, source, COLLAPSE_DAMAGE);
        world.spawnParticles(ParticleTypes.SONIC_BOOM, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        world.spawnParticles(ParticleTypes.PORTAL, center.x, center.y, center.z, 90, 0.55, 0.55, 0.55, 0.65);
        world.playSound(null, BlockPos.ofFloored(center), SoundEvents.ENTITY_GENERIC_EXPLODE.value(),
            SoundCategory.PLAYERS, 1.2f, 0.65f);
    }

    private DamageSource damageSource(ServerPlayerEntity owner) {
        // Sweeping attacks and recent hits must not swallow a copy or the final pulse.
        return new DamageSource(owner.getDamageSources().playerAttack(owner).getTypeRegistryEntry(), owner) {
            @Override public boolean isIn(TagKey<DamageType> tag) {
                return tag.equals(DamageTypeTags.BYPASSES_COOLDOWN) || super.isIn(tag);
            }

            @Override public Vec3d getPosition() { return center; }
        };
    }
}
