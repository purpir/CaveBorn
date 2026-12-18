package ru.purpir.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.event.SolarBronzeAxeHandler;
import ru.purpir.event.TimeStop;
import ru.purpir.minecart.MinecartTransportHandler;
import ru.purpir.element.reactions.ElementalReaction;
import ru.purpir.element.reactions.Moonlight;

@Mixin(Entity.class)
public class EntityMixin {
    @Unique private Vec3d caveborn$beforeMove;
    @Unique private double caveborn$thornDistance;
    @Unique private long caveborn$thornStart;

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void caveborn$beforeMove(MovementType type, Vec3d delta, CallbackInfo ci) {
        if (TimeStop.frozen((Entity) (Object) this)) {
            ci.cancel();
            return;
        }
        if (!((Object) this instanceof LivingEntity self)) return;
        var effect = ElementalReaction.effect(self);
        if (ElementalReaction.frozen(self) || Moonlight.rooted(self) || ru.purpir.event.ElementalSword.rooted(self)) {
            self.setVelocity(Vec3d.ZERO);
            ci.cancel();
        } else if (effect != null && effect.kind() == ElementalReaction.Kind.THORNS && self.getEntityWorld() instanceof ServerWorld) {
            if (caveborn$thornStart != effect.start()) {
                caveborn$thornStart = effect.start();
                caveborn$thornDistance = 0;
            }
            caveborn$beforeMove = self.getEntityPos();
        }
    }

    @Inject(method = "pushAwayFrom", at = @At("HEAD"), cancellable = true)
    private void caveborn$preventPush(Entity other, CallbackInfo ci) {
        if (TimeStop.frozen((Entity) (Object) this) || TimeStop.frozen(other)) ci.cancel();
    }

    @Inject(method = "move", at = @At("RETURN"))
    private void caveborn$afterMove(MovementType type, Vec3d delta, CallbackInfo ci) {
        if (caveborn$beforeMove == null) return;
        LivingEntity self = (LivingEntity) (Object) this;
        // Actual travel after collision, including fractions of a block. Teleports don't call move.
        caveborn$thornDistance += self.getEntityPos().distanceTo(caveborn$beforeMove);
        caveborn$beforeMove = null;
        int blocks = (int) caveborn$thornDistance;
        if (blocks > 0) {
            caveborn$thornDistance -= blocks;
            ((ElementalReaction.PeriodicDamage) self).caveborn$periodicDamage((ServerWorld) self.getEntityWorld(),
                Moonlight.active(self) ? 2f * blocks : blocks);
        }
    }

    @Inject(method = "handleFallDamage", at = @At("HEAD"), cancellable = true)
    private void caveborn$cancelBronzeAxeDoubleJumpFallDamage(double fallDistance, float damagePerDistance, DamageSource damageSource, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayerEntity player && SolarBronzeAxeHandler.consumeFallDamageProtection(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "interactAt", at = @At("HEAD"), cancellable = true)
    private void caveborn$chainMinecartInteract(PlayerEntity player, Vec3d hitPos, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (!MinecartTransportHandler.ENABLED) {
            return;
        }

        if (!((Object) this instanceof AbstractMinecartEntity cart)) {
            return;
        }

        ItemStack stack = player.getStackInHand(hand);
        if (!stack.isOf(Items.IRON_CHAIN)) {
            return;
        }

        ActionResult result = MinecartTransportHandler.handleEntityInteract(cart, player, hand, hitPos);
        if (result != ActionResult.PASS) {
            cir.setReturnValue(result);
        }
    }
}
