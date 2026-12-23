package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.event.BladeEffects;
import ru.purpir.event.SolarArmor;
import ru.purpir.event.BloodMoon;
import ru.purpir.event.SolarBronzeAxeHandler;
import ru.purpir.event.SolarTotemHandler;
import ru.purpir.eventaltar.EventAltarHandler;
import ru.purpir.element.reactions.ElementalReaction;
import ru.purpir.element.reactions.Moonlight;
import ru.purpir.world.Wind;

@Mixin(LivingEntity.class)
public class LivingEntityMixin implements ElementalReaction.PeriodicDamage {
    @Shadow protected float lastDamageTaken;

    @Inject(method = "tickMovement", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/LivingEntity;travel(Lnet/minecraft/util/math/Vec3d;)V"))
    private void caveborn$sandDrift(CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (entity.getEntityWorld().getRainGradient(1) <= 0 || !entity.isLogicalSideForUpdatingMovement()
                || !entity.isAlive() || entity.isSpectator() || entity.hasVehicle() || entity.isGliding()
                || entity.isTouchingWater() || entity.isInLava() || entity.isSleeping()) return;
        if (entity instanceof PlayerEntity player) {
            if (player.getAbilities().flying) return;
        } else if (!(entity instanceof MobEntity) || !entity.isPushable()) return;
        Wind wind = Wind.stormAt(entity.getEntityWorld(), entity.getEyePos());
        if (!wind.sandstorm()) return;
        double pressure = entity.isOnGround() ? 0.006 : 0.0014;
        if (entity instanceof MobEntity) {
            pressure *= Math.clamp(0.85 / entity.getWidth(), 0.35, 1.8)
                * (1 - entity.getAttributeValue(EntityAttributes.KNOCKBACK_RESISTANCE));
        }
        entity.addVelocity(wind.stormPush(entity.isSneaking() ? pressure * 0.3 : pressure));
    }

    @Override public void caveborn$periodicDamage(ServerWorld world, float damage) {
        // Keep periodic damage independent of both the previous and the next weapon hit.
        caveborn$spellDamage(world, world.getDamageSources().magic(), damage);
    }

    @Override public void caveborn$spellDamage(ServerWorld world, DamageSource source, float damage) {
        LivingEntity self = (LivingEntity) (Object) this;
        int cooldown = self.timeUntilRegen;
        float previous = lastDamageTaken;
        try {
            self.timeUntilRegen = 0;
            self.damage(world, source, damage);
        } finally {
            self.timeUntilRegen = cooldown;
            lastDamageTaken = previous;
        }
    }

    @ModifyReturnValue(method = "modifyAppliedDamage", at = @At("RETURN"))
    private float caveborn$reactionHit(float damage, DamageSource source, float base) {
        LivingEntity self = (LivingEntity) (Object) this;
        return SolarArmor.damage(self, source, ElementalReaction.onHit(self, source, damage));
    }

    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float caveborn$bloodMoonDamage(float amount, ServerWorld world, DamageSource source, float original) {
        return BloodMoon.damage(source, amount);
    }

    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
    private float caveborn$boiling(float amount) {
        LivingEntity self = (LivingEntity) (Object) this;
        return BloodMoon.healing(self, ElementalReaction.healing(self, amount));
    }

    @Inject(method = "setAbsorptionAmount", at = @At("HEAD"))
    private void caveborn$bloomHearts(float next, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        Moonlight.absorptionChanging(self, self instanceof ServerPlayerEntity p ? SolarArmor.absorptionChanging(p, next) : next);
    }

    @Unique
    private boolean caveborn$hadSolarTotem;

    @Inject(method = "tick", at = @At("TAIL"))
    private void caveborn$reactionParticles(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.getEntityWorld().isClient()) ElementalReaction.particles(self);
        else {
            ru.purpir.event.ElementalSword.expireSlow(self);
            Moonlight.tickShield(self);
        }
    }

    @Inject(method = "isImmobile", at = @At("HEAD"), cancellable = true)
    private void caveborn$bladeStun(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (ElementalReaction.frozen(self) || BladeEffects.stunned(self)) cir.setReturnValue(true);
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void caveborn$preventBladeJump(CallbackInfo ci) {
        var entity = (LivingEntity) (Object) this;
        if (ElementalReaction.frozen(entity) || Moonlight.rooted(entity)
            || BladeEffects.rooted(entity) || BladeEffects.stunned(entity)) ci.cancel();
    }

    // The alloy already saturates vanilla's 30-point attribute. Apply only the set bonus after that cap.
    @ModifyReturnValue(method = "getArmor", at = @At("RETURN"))
    private int caveborn$alloyDefense(int armor) {
        return (Object) this instanceof PlayerEntity player && ru.purpir.solar.ArmorSet.NETHERITE_TITANIUM.full(player)
            ? armor + 4 : armor;
    }

    @ModifyArg(method = "applyArmorToDamage", index = 3, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/DamageUtil;getDamageLeft(Lnet/minecraft/entity/LivingEntity;FLnet/minecraft/entity/damage/DamageSource;FF)F"))
    private float caveborn$ironBlade(LivingEntity target, float damage, DamageSource source, float armor, float toughness) {
        return source instanceof BladeEffects.BladeDamage hit && hit.piercesArmor() ? armor * 0.7F : armor;
    }

    @Inject(method = "handleFallDamage", at = @At("HEAD"), cancellable = true)
    private void caveborn$cancelBronzeAxeDoubleJumpFallDamage(double fallDistance, float damagePerDistance, DamageSource damageSource, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayerEntity player && SolarBronzeAxeHandler.consumeFallDamageProtection(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void caveborn$cancelSolarTotemDamage(ServerWorld world, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof PlayerEntity player && SolarTotemHandler.isImmortal(player, world)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "damage", at = @At(value = "FIELD",
        target = "Lnet/minecraft/entity/LivingEntity;timeUntilRegen:I", ordinal = 0), cancellable = true)
    private void caveborn$armorBlock(ServerWorld world, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayerEntity player && amount > 0
            && (player.timeUntilRegen <= 10 || amount > lastDamageTaken || source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_COOLDOWN))
            && SolarArmor.block(world, player, source)) cir.setReturnValue(false);
    }

    @Inject(method = "tryUseDeathProtector", at = @At("HEAD"), cancellable = true)
    private void caveborn$rememberSolarTotem(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayerEntity player && SolarArmor.revive(player, source)) {
            this.caveborn$hadSolarTotem = false;
            cir.setReturnValue(true);
            return;
        }
        this.caveborn$hadSolarTotem = SolarTotemHandler.hasSolarTotem((LivingEntity) (Object) this);
    }

    @Inject(method = "tryUseDeathProtector", at = @At("RETURN"))
    private void caveborn$applySolarTotem(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && this.caveborn$hadSolarTotem) {
            SolarTotemHandler.onSolarTotemUsed((LivingEntity) (Object) this);
        }
        this.caveborn$hadSolarTotem = false;
    }

    @Inject(method = "onDeath", at = @At("HEAD"))
    private void caveborn$trackEventAltarKill(DamageSource source, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (source.getAttacker() instanceof ServerPlayerEntity player) {
            if ((Object) this instanceof ru.purpir.entity.SolarPhantom) return;
            SolarArmor.kill(player, (LivingEntity) (Object) this);
            EventAltarHandler.onMobKilled(player, (LivingEntity) (Object) this);
            ru.purpir.event.SolarBronzeAxeHandler.onEntityKilled(player, (LivingEntity) (Object) this);
        }
    }
}
