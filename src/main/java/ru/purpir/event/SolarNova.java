package ru.purpir.event;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import ru.purpir.eventaltar.EventAltarHandler;

public final class SolarNova {
    private SolarNova() {}

    public static void launch(ServerWorld world, PlayerEntity owner, ItemStack stack) {
        Vec3d direction = owner.getRotationVec(1);
        spawn(world, owner, owner.getEyePos(), direction.multiply(1.65), false);
        owner.getItemCooldownManager().set(stack, 100);
        owner.incrementStat(Stats.USED.getOrCreateStat(Items.FIRE_CHARGE));
        if (owner instanceof ServerPlayerEntity player) EventAltarHandler.onSolarItemUsed(player, stack);
        stack.decrementUnlessCreative(1, owner);
        world.playSound(null, owner.getBlockPos(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 1, .7F);
    }

    private static void spawn(ServerWorld world, PlayerEntity owner, Vec3d origin, Vec3d velocity, boolean fragment) {
        var ball = new SmallFireballEntity(world, owner, velocity);
        ball.setPosition(origin);
        ball.setVelocity(velocity);
        ball.accelerationPower = fragment ? .025 : .08;
        ball.setAttached(SolarArsenal.FRAGMENT, fragment);
        world.spawnEntity(ball);
    }

    public static void impact(ServerWorld world, SmallFireballEntity ball, HitResult hit) {
        if (!(ball.getOwner() instanceof PlayerEntity owner)) return;
        Vec3d center = hit.getPos().subtract(ball.getVelocity().normalize().multiply(.08));
        if (ball.getAttachedOrElse(SolarArsenal.FRAGMENT, false)) {
            if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof LivingEntity target
                    && SolarArsenal.enemy(owner, target)) {
                SolarArsenal.strike(world, owner, target, center, 3, 0);
            }
            world.spawnParticles(ParticleTypes.FLAME, center.x, center.y, center.z, 7, .1, .1, .1, .05);
            return;
        }
        for (var target : SolarArsenal.enemies(world, owner, center, 5.5)) {
            SolarArsenal.strike(world, owner, target, center, 12, 1.15);
        }
        SolarCastVisual.burst(world, SolarCastVisual.Kind.NOVA, center);
        world.playSound(null, BlockPos.ofFloored(center), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, 1, 1.15F);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.TAU / 8;
            spawn(world, owner, center, new Vec3d(.8 * Math.cos(a), .09, .8 * Math.sin(a)), true);
        }
    }
}
