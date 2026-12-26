package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.component.type.UseCooldownComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import ru.purpir.Caveborn;
import ru.purpir.effect.ModStatusEffects;
import ru.purpir.eventaltar.EventAltarHandler;


import java.util.Optional;

public final class SolarHornAbility {
    public static final int COOLDOWN = 60 * 20;
    public static final int EFFECT_DURATION = 5 * 20;
    public static final double RADIUS = 12.5;
    public static final Identifier COOLDOWN_GROUP = Identifier.of(Caveborn.MOD_ID, "solar_goat_horn");
    public static final UseCooldownComponent COOLDOWN_COMPONENT =
        new UseCooldownComponent(60.0F, Optional.of(COOLDOWN_GROUP));
    private static final AttachmentType<Long> READY = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "solar_horn_ready"), b -> b.persistent(Codec.LONG).copyOnDeath());
    private static final AttachmentType<Long> DAZED = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "solar_horn_dazed"), b -> b.persistent(Codec.LONG));


    private SolarHornAbility() {}

    public static void register() {
        SolarCastVisual.register();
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

    public static boolean isDazed(MobEntity mob) {
        return mob.getAttachedOrElse(DAZED, 0L) > mob.getEntityWorld().getTime()
            && mob.hasStatusEffect(StatusEffects.BLINDNESS);
    }

    public static void forgetTarget(MobEntity mob) {
        if (mob.getTarget() != null) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        mob.getBrain().forget(MemoryModuleType.ATTACK_TARGET);
    }

    public static void cast(ServerWorld world, PlayerEntity owner, ItemStack stack) {
        owner.setAttached(READY, world.getTime() + COOLDOWN);
        owner.getItemCooldownManager().set(COOLDOWN_GROUP, COOLDOWN);
        Vec3d center = owner.getBoundingBox().getCenter();
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class,
                Box.of(center, RADIUS * 2, 8, RADIUS * 2), e -> e.isAlive())) {
            if (target.getEntityPos().subtract(owner.getEntityPos()).horizontalLengthSquared() > RADIUS * RADIUS
                    || Math.abs(target.getY() - owner.getY()) > 4
                    || !(target instanceof PlayerEntity || target.getType().getSpawnGroup() == SpawnGroup.MONSTER
                         || BladeDanceHandler.hostile(owner, target))
                    || !BladeDanceHandler.eligible(owner, target) || target.isInvulnerable()
                    || !owner.canSee(target)) continue;
            if (!target.damage(world, owner.getDamageSources().playerAttack(owner), 10.0F) || !target.isAlive()) continue;
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, EFFECT_DURATION, 0), owner);
            target.addStatusEffect(new StatusEffectInstance(ModStatusEffects.CHILL, EFFECT_DURATION, 0), owner);
            if (!target.isFireImmune()) target.setOnFireFor(5.0F);
            if (target instanceof MobEntity mob) {
                mob.setAttached(DAZED, world.getTime() + EFFECT_DURATION);
                forgetTarget(mob);
            }
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getBodyY(0.5), target.getZ(),
                14, 0.35, 0.4, 0.35, 0.12);
        }
        world.playSound(null, BlockPos.ofFloored(center), SoundEvents.ENTITY_WARDEN_SONIC_BOOM,
            SoundCategory.PLAYERS, 0.8F, 1.6F);
        SolarCastVisual.horn(world, center);
        if (owner instanceof ServerPlayerEntity player) EventAltarHandler.onSolarItemUsed(player, stack);
    }
}
