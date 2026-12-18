package ru.purpir.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.event.TimeStop;

import java.util.function.Consumer;

@Mixin(World.class)
abstract class TimeStopWorldMixin {
    // Both client and server pass root entities through this wrapper, including their passenger trees.
    @Inject(method = "tickEntity", at = @At("HEAD"), cancellable = true)
    private void caveborn$stopEntity(Consumer<Entity> tick, Entity entity, CallbackInfo ci) {
        if (TimeStop.frozen(entity)) {
            entity.resetPosition();
            for (Entity passenger : entity.getPassengersDeep()) {
                passenger.resetPosition();
                // A rider must still be able to dismount a stopped vehicle.
                if (passenger instanceof PlayerEntity player && player.hasVehicle()) {
                    player.age++;
                    player.tickRiding();
                }
            }
            ci.cancel();
        }
    }

    // Vanilla defers block events (including piston motion) and skips block entity ticks here.
    @Inject(method = "shouldTickBlockPos", at = @At("HEAD"), cancellable = true)
    private void caveborn$stopBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (TimeStop.remaining((World) (Object) this, pos) > 0) cir.setReturnValue(false);
    }
}
