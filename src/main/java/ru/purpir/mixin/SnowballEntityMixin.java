package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.enchantment.SolarInfusionSystem;

@Mixin(SnowballEntity.class)
public abstract class SnowballEntityMixin extends ThrownItemEntity {
    protected SnowballEntityMixin(EntityType<? extends ThrownItemEntity> type, World world) {
        super(type, world);
    }

    // Both hand throws and dispensers use this launch overload.
    @Override
    public void setVelocity(double x, double y, double z, float speed, float divergence) {
        if (SolarInfusionSystem.isInfused(getStack())) {
            speed *= 2.0F;
            divergence = 0.0F;
        }
        super.setVelocity(x, y, z, speed, divergence);
    }

    // The thrown item's stack is tracked and saved by vanilla, so both sides use the same gravity.
    @Override
    protected double getGravity() {
        double gravity = super.getGravity();
        return SolarInfusionSystem.isInfused(getStack()) ? gravity * 0.5 : gravity;
    }

    // Keep the vanilla damage source and single hit, including its extra damage against blazes.
    @WrapOperation(method = "onEntityHit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/Entity;serverDamage(Lnet/minecraft/entity/damage/DamageSource;F)V"))
    private void caveborn$damageSolarSnowballTarget(Entity target, DamageSource source, float damage,
                                                   Operation<Void> original) {
        if (caveborn$canAffectTarget(target)) {
            damage += 2.0F;
        }
        original.call(target, source, damage);
    }

    @Inject(method = "onEntityHit", at = @At("TAIL"))
    private void caveborn$igniteSolarSnowballTarget(EntityHitResult hit, CallbackInfo ci) {
        Entity target = hit.getEntity();
        if (caveborn$canAffectTarget(target) && !target.isFireImmune()) {
            target.setOnFireFor(5.0F);
        }
    }

    @Unique
    private boolean caveborn$canAffectTarget(Entity entity) {
        if (!(getEntityWorld() instanceof ServerWorld) || !SolarInfusionSystem.isInfused(getStack())
                || !(entity instanceof LivingEntity target) || target == getOwner()
                || !target.isAlive() || target.isInvulnerable()) {
            return false;
        }
        return !(target instanceof PlayerEntity player)
                || (!player.getAbilities().invulnerable && !player.isSpectator()
                    && (!(getOwner() instanceof PlayerEntity owner) || player.shouldDamagePlayer(owner)));
    }
}
