package ru.purpir.mixin;

import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.event.SolarArsenal;
import ru.purpir.event.SolarHarpoon;

@Mixin(FishingBobberEntity.class)
public class FishingBobberEntityMixin {
    @Unique private BlockPos caveborn$anchor;

    @ModifyConstant(method = "removeIfInvalid", constant = @Constant(doubleValue = 1024.0))
    private double caveborn$doubleRange(double squared) {
        return ((FishingBobberEntity) (Object) this).hasAttached(SolarArsenal.HARPOON) ? squared * 4 : squared;
    }

    @ModifyConstant(method = "tick", constant = @Constant(doubleValue = -0.03))
    private double caveborn$anchorGravity(double gravity) {
        var hook = (FishingBobberEntity) (Object) this;
        return hook.hasAttached(SolarArsenal.HARPOON) && hook.hasNoGravity() ? 0 : gravity;
    }

    @Inject(method = "onBlockHit", at = @At("TAIL"))
    private void caveborn$anchor(BlockHitResult hit, CallbackInfo ci) {
        var hook = (FishingBobberEntity) (Object) this;
        if (!hook.hasAttached(SolarArsenal.HARPOON)) return;
        caveborn$anchor = hit.getBlockPos();
        hook.setPosition(hit.getPos().add(Vec3d.of(hit.getSide().getVector()).multiply(.12)));
        hook.setVelocity(Vec3d.ZERO);
        hook.setNoGravity(true);
        hook.velocityModified = true;
    }

    @Inject(method = "use", at = @At(value = "FIELD", ordinal = 0,
        target = "Lnet/minecraft/entity/projectile/FishingBobberEntity;hookedEntity:Lnet/minecraft/entity/Entity;"), cancellable = true)
    private void caveborn$reel(ItemStack rod, CallbackInfoReturnable<Integer> cir) {
        if (SolarHarpoon.reel((FishingBobberEntity) (Object) this, rod, caveborn$anchor)) cir.setReturnValue(1);
    }
}
