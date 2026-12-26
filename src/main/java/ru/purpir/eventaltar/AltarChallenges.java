package ru.purpir.eventaltar;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.SkeletonEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import ru.purpir.eventaltar.util.AltarMobAiUtil;
import ru.purpir.network.ModPackets;

import java.util.*;

final class AltarChallenges {
    private static final AttachmentType<List<ActiveChallenge>> ACTIVE = AttachmentRegistry.create(
        Identifier.of("caveborn", "altar_challenges"));
    static final AttachmentType<Boolean> SUMMONED = AttachmentRegistry.create(
        Identifier.of("caveborn", "altar_enemy"), b -> b.persistent(Codec.BOOL));
    private static final AttachmentType<Long> WAVES = cooldown("waves");
    private static final AttachmentType<Long> DEFENSE = cooldown("defense");
    private static final String KEY = "event_altar.caveborn.challenge.";

    private static AttachmentType<Long> cooldown(String mode) {
        return AttachmentRegistry.create(Identifier.of("caveborn", "altar_ready_" + mode),
            b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    private static List<ActiveChallenge> active(ServerWorld world) {
        return world.getAttachedOrCreate(ACTIVE, ArrayList::new);
    }

    static void register() {
        ServerTickEvents.END_WORLD_TICK.register(AltarChallenges::tickChallenges);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            cancelFor(handler.player.getEntityWorld(), handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) ->
            cancelFor(from, player));
        ServerEntityWorldChangeEvents.AFTER_ENTITY_CHANGE_WORLD.register((old, replacement, from, to) -> {
            if (!old.hasAttached(SUMMONED)) return;
            for (var c : List.copyOf(active(from))) {
                if (c.spawned.contains(old.getUuid())) cancel(from, c);
            }
            replacement.discard();
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity player) cancelFor(player.getEntityWorld(), player);
            if (entity.hasAttached(SUMMONED) && entity.getEntityWorld() instanceof ServerWorld world) {
                for (var c : active(world)) {
                    c.spawned.remove(entity.getUuid());
                    c.altarAttackCooldowns.remove(entity.getUuid());
                }
            }
        });
        ServerLivingEntityEvents.MOB_CONVERSION.register((old, replacement, context) -> {
            if (!old.hasAttached(SUMMONED) || !(old.getEntityWorld() instanceof ServerWorld world)) return;
            for (var c : active(world)) {
                if (c.spawned.remove(old.getUuid())) {
                    c.altarAttackCooldowns.remove(old.getUuid());
                    c.spawned.add(replacement.getUuid());
                    mark(replacement);
                }
            }
        });
        // Unloaded enemies keep their marker. If the owner left while they were unloaded,
        // discard them after the chunk finishes loading, without loading it for cleanup.
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity.hasAttached(SUMMONED)) {
                world.getAttachedOrCreate(LOADED, HashSet::new).add(entity.getUuid());
            }
        });
    }

    private static final AttachmentType<Set<UUID>> LOADED = AttachmentRegistry.create(
        Identifier.of("caveborn", "altar_loaded_enemies"));

    private static void cancelFor(ServerWorld world, ServerPlayerEntity player) {
        for (var c : List.copyOf(active(world))) {
            if (c.playerUuid.equals(player.getUuid())) cancel(world, c);
        }
    }

    static void cancelAt(ServerWorld world, BlockPos origin) {
        for (var c : List.copyOf(active(world))) {
            if (c.origin.equals(origin)) cancel(world, c);
        }
    }

    private static void cancel(ServerWorld world, ActiveChallenge challenge) {
        if (!active(world).remove(challenge)) return;
        cleanupChallenge(world, challenge);
        var player = world.getPlayerByUuid(challenge.playerUuid);
        if (player != null) player.sendMessage(Text.translatable(KEY + "failed"), true);
    }

    static boolean activeAt(ServerWorld world, BlockPos origin) {
        return active(world).stream().anyMatch(c -> c.origin.equals(origin));
    }

    static int seconds(ServerPlayerEntity player, boolean defend) {
        long left = player.getAttachedOrElse(defend ? DEFENSE : WAVES, 0L) - player.getEntityWorld().getTime();
        return (int) Math.max(0, (left + 19) / 20);
    }

    static boolean start(ServerPlayerEntity player, BlockPos origin, int level, boolean defend) {
        var world = player.getEntityWorld();
        String error = null;
        if (world.getDifficulty() == Difficulty.PEACEFUL) error = "peaceful";
        else if (activeAt(world, origin)) error = "active";
        else if (seconds(player, defend) > 0) error = "cooldown";
        if (error != null) {
            player.sendMessage(Text.translatable(KEY + error), false);
            return false;
        }
        player.setAttached(defend ? DEFENSE : WAVES, world.getTime() + 2400);
        var c = new ActiveChallenge(defend, player.getUuid(), origin, level);
        active(world).add(c);
        ServerPlayNetworking.send(player, new ModPackets.AltarScenePayload("start"));
        countdown(player, c);
        return true;
    }

    private static void countdown(ServerPlayerEntity player, ActiveChallenge c) {
        String mode = c.wave > 0 ? "next" : c.defend ? "prepare_defend" : "prepare_wave";
        player.sendMessage(Text.translatable(KEY + mode, c.countdown / 20), true);
    }

    private static void tickChallenges(ServerWorld world) {
        var loaded = world.removeAttached(LOADED);
        if (loaded != null) {
            for (var id : loaded) {
                if (active(world).stream().noneMatch(c -> c.spawned.contains(id))
                        && world.getEntity(id) instanceof MobEntity mob && mob.hasAttached(SUMMONED)) mob.discard();
            }
        }
        for (var c : List.copyOf(active(world))) {
            var player = world.getServer().getPlayerManager().getPlayer(c.playerUuid);
            if (player == null || !player.isAlive() || player.isSpectator() || player.getEntityWorld() != world
                    || world.getDifficulty() == Difficulty.PEACEFUL) {
                cancel(world, c);
                continue;
            }
            if (!EventAltarHandler.loaded(world, c.origin)) continue;
            if (!EventAltarHandler.isValidAltar(world, c.origin)) {
                cancel(world, c);
                continue;
            }
            if (c.countdown > 0) {
                if (--c.countdown == 0) spawnChallengeWave(world, c, player);
                else if (c.countdown % 20 == 0) countdown(player, c);
                continue;
            }

            // Only confirmed deaths advance the wave. A missing UUID may be in an unloaded chunk.
            for (UUID id : c.spawned) {
                if (!(world.getEntity(id) instanceof MobEntity mob) || !mob.isAlive()) continue;
                if (c.defend) {
                    if (AltarMobAiUtil.isNearBlock(mob, c.origin, 2.2)) tickAltarAttack(world, c, mob);
                    else {
                        AltarMobAiUtil.moveToBlock(mob, c.origin, 0.62 + c.level * 0.012);
                        c.altarAttackCooldowns.remove(id);
                    }
                } else if (mob.getTarget() == null) mob.setTarget(player);
            }
            if (c.hp <= 0) {
                cancel(world, c);
            } else if (!c.spawned.isEmpty()) {
                if (world.getTime() % 10 == 0) player.sendMessage(Text.translatable(
                    KEY + (c.defend ? "defense_status" : "wave_status"), c.wave, c.maxWaves, c.spawned.size(), c.hp), true);
            } else if (c.wave >= c.maxWaves) {
                active(world).remove(c);
                var data = EventAltarSavedData.get(world.getServer());
                AltarRewards.deliver(player, world, c.origin, c.defend
                    ? EventAltarChallengeRewards.defendRewards(data.getAltarLevel(), world.random)
                    : EventAltarChallengeRewards.waveRewards(data.getAltarLevel(), world.random));
                data.addAltarXp((c.defend ? 55 : 45) + data.getAltarLevel() * 5);
                player.sendMessage(Text.translatable(KEY + "won"), true);
            } else {
                c.countdown = 100;
                countdown(player, c);
            }
        }
    }

    private static void mark(MobEntity mob) {
        mob.setPersistent();
        mob.setGlowing(true);
        mob.setAttached(SUMMONED, true);
    }

    private static void tickAltarAttack(ServerWorld world, ActiveChallenge challenge, MobEntity mob) {
        UUID uuid = mob.getUuid();
        int cooldown = challenge.altarAttackCooldowns.getOrDefault(uuid, 0);
        if (cooldown > 0) {
            challenge.altarAttackCooldowns.put(uuid, cooldown - 1);
            return;
        }

        challenge.hp -= 5;
        challenge.altarAttackCooldowns.put(uuid, 60);
        mob.swingHand(Hand.MAIN_HAND);
        mob.getNavigation().stop();
        world.playSound(null, challenge.origin, SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, SoundCategory.HOSTILE, 0.75F, 0.85F);
        world.spawnParticles(ParticleTypes.CRIT, challenge.origin.getX() + 0.5, challenge.origin.getY() + 0.9, challenge.origin.getZ() + 0.5, 8, 0.35, 0.35, 0.35, 0.05);
    }

    private static void spawnChallengeWave(ServerWorld world, ActiveChallenge challenge, ServerPlayerEntity player) {
        challenge.wave++;
        int count = 3 + challenge.level + challenge.wave * 2;
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            MobEntity mob = (i + challenge.wave + challenge.level) % 3 == 0
                ? EntityType.SKELETON.create(world, SpawnReason.TRIGGERED)
                : EntityType.ZOMBIE.create(world, SpawnReason.TRIGGERED);
            if (mob == null) {
                continue;
            }
            double angle = (Math.PI * 2.0 * i) / Math.max(1, count);
            double radius = 8.0 + world.random.nextDouble() * 4.0;
            BlockPos spawnPos = findChallengeSpawnPos(world, challenge.origin, angle, radius);
            if (spawnPos == null) continue;
            mob.refreshPositionAndAngles(
                spawnPos.getX() + 0.5,
                spawnPos.getY(),
                spawnPos.getZ() + 0.5,
                world.random.nextFloat() * 360.0F,
                0.0F
            );
            if (mob instanceof SkeletonEntity skeleton) {
                skeleton.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BOW));
            }
            mark(mob);
            var health = mob.getAttributeInstance(EntityAttributes.MAX_HEALTH);
            health.setBaseValue(health.getBaseValue() + challenge.level * 1.5);
            mob.setHealth(mob.getMaxHealth());
            if (!challenge.defend) {
                mob.setTarget(player);
            }
            if (world.spawnEntity(mob)) {
                spawned++;
                challenge.spawned.add(mob.getUuid());
            }
        }
        if (spawned == 0) {
            challenge.wave--;
            if (++challenge.spawnAttempts >= 5) cancel(world, challenge);
            else challenge.countdown = 20;
            return;
        }
        challenge.spawnAttempts = 0;
        player.sendMessage(Text.translatable(KEY + "wave_status", challenge.wave, challenge.maxWaves,
            challenge.spawned.size()), true);
    }

    private static BlockPos findChallengeSpawnPos(ServerWorld world, BlockPos origin, double angle, double radius) {
        int baseX = origin.getX() + (int) Math.round(Math.cos(angle) * radius);
        int baseZ = origin.getZ() + (int) Math.round(Math.sin(angle) * radius);
        if (!world.isChunkLoaded(new BlockPos(baseX, origin.getY(), baseZ))) return null;
        for (int dy = 8; dy >= -5; dy--) {
            BlockPos pos = new BlockPos(baseX, origin.getY() + dy, baseZ);
            if (world.getBlockState(pos.down()).isSolidBlock(world, pos.down()) &&
                world.getBlockState(pos).isAir() &&
                world.getBlockState(pos.up()).isAir()) {
                return pos;
            }
        }
        return null;
    }

    private static void cleanupChallenge(ServerWorld world, ActiveChallenge challenge) {
        for (UUID uuid : challenge.spawned) {
            net.minecraft.entity.Entity entity = world.getEntity(uuid);
            if (entity instanceof MobEntity mob) {
                mob.discard();
            }
        }
        challenge.altarAttackCooldowns.clear();
    }

    private static final class ActiveChallenge {
        final boolean defend;
        final UUID playerUuid;
        final BlockPos origin;
        final int level;
        final int maxWaves;
        final Set<UUID> spawned = new HashSet<>();
        final Map<UUID, Integer> altarAttackCooldowns = new HashMap<>();
        int wave;
        int spawnAttempts;
        int countdown;
        int hp = 100;

        ActiveChallenge(boolean defend, UUID playerUuid, BlockPos origin, int level) {
            this.defend = defend;
            this.playerUuid = playerUuid;
            this.origin = origin.toImmutable();
            this.level = level;
            this.maxWaves = Math.min(4, 2 + level / 4);
            this.countdown = defend ? 100 : 200;
        }
    }
}
