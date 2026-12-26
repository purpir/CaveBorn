package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.component.type.UseCooldownComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import ru.purpir.Caveborn;
import ru.purpir.eventaltar.EventAltarHandler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class SolarHornAbility {
    public static final int COOLDOWN = 60 * 20;
    public static final double RADIUS = 12.5;
    public static final Identifier COOLDOWN_GROUP = Identifier.of(Caveborn.MOD_ID, "solar_goat_horn");
    public static final UseCooldownComponent COOLDOWN_COMPONENT =
        new UseCooldownComponent(60.0F, Optional.of(COOLDOWN_GROUP));
    private static final AttachmentType<Long> READY = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "solar_horn_ready"), b -> b.persistent(Codec.LONG).copyOnDeath());
    public static final int TRAVEL = 15;
    private record Wave(PlayerEntity owner, Vec3d center, long start, Set<Integer> hit) {}
    private static final AttachmentType<List<Wave>> WAVES = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "horn_waves"));

    private SolarHornAbility() {}

    public static void register() {
        SolarCastVisual.register();
        ServerTickEvents.END_WORLD_TICK.register(SolarHornAbility::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> restoreCooldown(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> restoreCooldown(player));
    }

    public static boolean restoreCooldown(PlayerEntity player) {
        long left = player.getAttachedOrElse(READY, 0L) - player.getEntityWorld().getTime();
        if (left <= 0) return false;
        player.getItemCooldownManager().set(COOLDOWN_GROUP, (int) Math.min(COOLDOWN, left));
        return true;
    }

    public static void clearCooldown(ServerPlayerEntity player) {
        player.removeAttached(READY);
        player.getItemCooldownManager().remove(COOLDOWN_GROUP);
    }

    public static void cast(ServerWorld world, PlayerEntity owner, ItemStack stack) {
        owner.setAttached(READY, world.getTime() + COOLDOWN);
        owner.getItemCooldownManager().set(COOLDOWN_GROUP, COOLDOWN);
        Vec3d center = owner.getBoundingBox().getCenter();
        world.getAttachedOrCreate(WAVES, ArrayList::new)
            .add(new Wave(owner, center, world.getTime(), new HashSet<>()));
        world.playSound(null, BlockPos.ofFloored(center), SoundEvents.ENTITY_WARDEN_SONIC_BOOM,
            SoundCategory.PLAYERS, 0.8F, 1.6F);
        SolarCastVisual.horn(world, center);
        if (owner instanceof ServerPlayerEntity player) EventAltarHandler.onSolarItemUsed(player, stack);
    }

    private static void tick(ServerWorld world) {
        var waves = world.getAttached(WAVES);
        if (waves == null) return;
        waves.removeIf(wave -> advance(world, wave));
        if (waves.isEmpty()) world.removeAttached(WAVES);
    }

    private static boolean advance(ServerWorld world, Wave wave) {
        PlayerEntity owner = wave.owner;
        if (owner.isRemoved() || owner.getEntityWorld() != world) return true;
        long age = world.getTime() - wave.start;
        double radius = RADIUS * Math.min(1, age / (double) TRAVEL);
        for (var target : SolarArsenal.enemies(world, owner, wave.center, radius)) {
            if (!wave.hit.add(target.getId())) continue;
            SolarArsenal.strike(world, owner, target, wave.center, 10, 1.65);
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getBodyY(0.5), target.getZ(),
                14, 0.35, 0.4, 0.35, 0.12);
        }
        if (age < TRAVEL) return false;
        BlockPos feet = BlockPos.ofFloored(wave.center.add(0, -0.75, 0));
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                double d = Math.hypot(x, z);
                if (d >= 11.5 && d < RADIUS) SolarArsenal.ignite(world, owner, feet.add(x, 0, z));
            }
        }
        world.playSound(null, feet, SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 1.2F, 0.7F);
        return true;
    }
}
