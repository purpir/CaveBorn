package ru.purpir.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.event.BladeDanceHandler;
import ru.purpir.element.reactions.ElementalReaction;
import ru.purpir.event.EventHorizon;
import ru.purpir.event.TimeStop;
import ru.purpir.solar.BladeDance;

@Mixin(PlayerEntity.class)
public class PlayerEntityMixin {
    @Inject(method = "collideWithEntity", at = @At("HEAD"), cancellable = true)
    private void caveborn$pausePickup(Entity entity, CallbackInfo ci) {
        if (TimeStop.frozen(entity)) ci.cancel();
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void caveborn$preventFrozenAttack(Entity victim, CallbackInfo ci) {
        if (ElementalReaction.frozen((PlayerEntity) (Object) this)) ci.cancel();
    }

    @Inject(method = "applyDamage", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/player/PlayerEntity;setAbsorptionAmount(F)V", shift = At.Shift.AFTER))
    private void caveborn$armorCounter(net.minecraft.server.world.ServerWorld world,
            net.minecraft.entity.damage.DamageSource source, float amount, CallbackInfo ci, @Local(index = 4) float applied) {
        if ((Object) this instanceof ServerPlayerEntity player)
            ru.purpir.event.SolarArmor.afterDamage(world, player, source, applied);
    }

    // This point runs once after a successful primary hit, excluding sweep damage and missed attacks.
    @Inject(method = "attack", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/player/PlayerEntity;onAttacking(Lnet/minecraft/entity/Entity;)V"))
    private void caveborn$meleeHit(Entity victim, CallbackInfo ci, @Local(index = 3) ItemStack weapon,
            @Local(index = 6) float charge, @Local(index = 9) boolean critical, @Local(index = 10) float damage) {
        if ((Object) this instanceof ServerPlayerEntity player && victim instanceof LivingEntity target) {
            // Same strong-attack cutoff as vanilla, including the first tick eligible for a crit.
            if (charge > .9F && weapon.isOf(ru.purpir.item.ModItems.ELEMENTAL_SWORD))
                ru.purpir.event.ElementalSword.hit(player, target);
            ru.purpir.event.SolarArmor.hit(player, target);
            EventHorizon.shareHit(player, target, damage);
            var blade = BladeDance.infused(weapon);
            if (blade != null) BladeDanceHandler.hit(player, target, blade, damage, charge, critical);
        }
    }
}
