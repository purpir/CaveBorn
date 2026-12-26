package ru.purpir.event;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.eventaltar.EventAltarHandler;

public final class SolarHarpoon {
    private SolarHarpoon() {}

    public static boolean reel(FishingBobberEntity hook, ItemStack stack, BlockPos anchor) {
        if (!hook.hasAttached(SolarArsenal.HARPOON) || !SolarInfusionSystem.isInfused(stack)
                || !(hook.getEntityWorld() instanceof ServerWorld world)
                || !(hook.getPlayerOwner() instanceof ServerPlayerEntity owner)
                || owner.getItemCooldownManager().isCoolingDown(stack)) return false;
        if (hook.getHookedEntity() instanceof LivingEntity target && SolarArsenal.enemy(owner, target)) {
            if (target.damage(world, owner.getDamageSources().playerAttack(owner), 6) && target.isAlive()) {
                if (!target.isFireImmune()) target.setOnFireFor(4);
                pull(target, owner.getEntityPos());
            }
        } else if (anchor != null && !world.getBlockState(anchor).getCollisionShape(world, anchor).isEmpty()) {
            pull(owner, hook.getEntityPos());
        } else {
            return false;
        }
        owner.getItemCooldownManager().set(stack, 200);
        EventAltarHandler.onSolarItemUsed(owner, stack);
        world.playSound(null, owner.getBlockPos(), SoundEvents.BLOCK_CHAIN_BREAK, SoundCategory.PLAYERS, 1, .7F);
        hook.discard();
        return true;
    }

    private static void pull(Entity entity, Vec3d destination) {
        Vec3d offset = destination.subtract(entity.getEntityPos());
        entity.fallDistance = 0;
        entity.setVelocity(offset.normalize().multiply(Math.min(3.2, offset.length() * .23 + .5)).add(0, .35, 0));
        entity.velocityModified = true;
        if (entity instanceof ServerPlayerEntity player) player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
    }
}
