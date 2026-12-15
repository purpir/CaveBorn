package ru.purpir.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.purpir.enchantment.SolarAwakening;
import ru.purpir.event.SolarTridentHandler;

@Mixin(TridentEntity.class)
public abstract class TridentEntityMixin {
    @Shadow public int returnTimer;
    @Shadow public abstract ItemStack getWeaponStack();
    @Unique private boolean caveborn$offhandPull;

    @Inject(method = "<init>(Lnet/minecraft/world/World;Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;)V",
        at = @At("RETURN"))
    private void caveborn$rememberHand(World world, LivingEntity owner, ItemStack stack, CallbackInfo ci) {
        caveborn$offhandPull = owner.getActiveHand() == Hand.OFF_HAND && SolarAwakening.rank(stack) == 3;
    }

    @Inject(method = "writeCustomData", at = @At("TAIL"))
    private void caveborn$writePull(WriteView view, CallbackInfo ci) {
        if (caveborn$offhandPull) {
            view.putBoolean("caveborn:offhand_pull", true);
        }
    }

    @Inject(method = "readCustomData", at = @At("TAIL"))
    private void caveborn$readPull(ReadView view, CallbackInfo ci) {
        caveborn$offhandPull = view.getBoolean("caveborn:offhand_pull", false) && SolarAwakening.rank(getWeaponStack()) == 3;
    }

    @Inject(method = "onBlockHitEnchantmentEffects", at = @At("TAIL"))
    private void caveborn$grapple(ServerWorld world, BlockHitResult hit, ItemStack stack, CallbackInfo ci) {
        TridentEntity trident = (TridentEntity) (Object) this;
        if (caveborn$offhandPull && trident.getOwner() instanceof ServerPlayerEntity player) {
            caveborn$offhandPull = false;
            SolarTridentHandler.grapple(player, hit);
        }
    }

    @ModifyArgs(method = "onEntityHit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/Entity;sidedDamage(Lnet/minecraft/entity/damage/DamageSource;F)Z"))
    private void caveborn$addSolarDamage(Args args, EntityHitResult hit) {
        ItemStack stack = getWeaponStack();
        if (SolarAwakening.supports(stack) && hit.getEntity() instanceof LivingEntity target) {
            // A second damage call would be suppressed by the hit's invulnerability frames.
            float damage = args.get(1);
            args.set(1, damage + SolarTridentHandler.bonusDamage(target, SolarAwakening.rank(stack)));
        }
    }

    @Inject(method = "onEntityHit", at = @At("TAIL"))
    private void caveborn$applySolarTridentHit(EntityHitResult hit, CallbackInfo ci) {
        TridentEntity trident = (TridentEntity) (Object) this;
        boolean offhand = caveborn$offhandPull;
        caveborn$offhandPull = false;
        if (trident.getEntityWorld() instanceof ServerWorld world && SolarAwakening.supports(getWeaponStack())
                && hit.getEntity() instanceof LivingEntity target) {
            SolarTridentHandler.onHit(world, trident, target, SolarAwakening.rank(getWeaponStack()), offhand);
        }
    }

    @Inject(method = "getLoyalty", at = @At("RETURN"), cancellable = true)
    private void caveborn$awakenLoyalty(ItemStack stack, CallbackInfoReturnable<Byte> cir) {
        int rank = SolarAwakening.rank(stack);
        if (rank > 0) {
            int loyalty = cir.getReturnValue();
            int acceleration = rank >= 2 ? Math.max(1, loyalty) * 6 : loyalty * 3;
            cir.setReturnValue((byte) Math.min(127, acceleration));
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/projectile/PersistentProjectileEntity;tick()V"))
    private void caveborn$boostSolarLoyaltyReturn(CallbackInfo ci) {
        TridentEntity trident = (TridentEntity) (Object) this;
        if (returnTimer <= 0 || !SolarAwakening.supports(getWeaponStack())) {
            return;
        }
        Entity owner = trident.getOwner();
        if (owner == null) {
            return;
        }

        Vec3d pull = owner.getEyePos().subtract(trident.getEntityPos());
        if (SolarAwakening.rank(getWeaponStack()) == 0) {
            trident.setVelocity(trident.getVelocity().add(pull.normalize().multiply(0.08)));
        } else if (pull.lengthSquared() <= trident.getVelocity().lengthSquared()) {
            // A fast return can otherwise skip the owner's pickup box entirely.
            trident.setVelocity(pull);
        }
    }
}
