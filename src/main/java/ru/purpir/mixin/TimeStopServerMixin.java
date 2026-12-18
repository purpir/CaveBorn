package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.event.TimeStop;

@Mixin(ServerWorld.class)
abstract class TimeStopServerMixin {
    // Catch overdue ticks from chunks that weren't loaded when the sphere opened.
    @Inject(method = "tickBlock", at = @At("HEAD"), cancellable = true)
    private void caveborn$delayBlock(BlockPos pos, Block block, CallbackInfo ci) {
        ServerWorld world = (ServerWorld) (Object) this;
        int delay = TimeStop.remaining(world, pos);
        if (delay > 0) {
            world.scheduleBlockTick(pos, block, 1);
            ci.cancel();
        }
    }

    @Inject(method = "tickFluid", at = @At("HEAD"), cancellable = true)
    private void caveborn$delayFluid(BlockPos pos, Fluid fluid, CallbackInfo ci) {
        ServerWorld world = (ServerWorld) (Object) this;
        int delay = TimeStop.remaining(world, pos);
        if (delay > 0) {
            world.scheduleFluidTick(pos, fluid, 1);
            ci.cancel();
        }
    }

    @WrapWithCondition(method = "tickChunk", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/block/BlockState;randomTick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/math/random/Random;)V"))
    private boolean caveborn$allowGrowth(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        return TimeStop.remaining(world, pos) == 0;
    }

    @WrapWithCondition(method = "tickChunk", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/fluid/FluidState;onRandomTick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/math/random/Random;)V"))
    private boolean caveborn$allowFluid(FluidState state, ServerWorld world, BlockPos pos, Random random) {
        return TimeStop.remaining(world, pos) == 0;
    }

    @Inject(method = "tickIceAndSnow", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/math/BlockPos;down()Lnet/minecraft/util/math/BlockPos;"), cancellable = true)
    private void caveborn$pauseSnow(BlockPos sample, CallbackInfo ci, @Local(ordinal = 1) BlockPos surface) {
        ServerWorld world = (ServerWorld) (Object) this;
        if (TimeStop.remaining(world, surface) > 0 || TimeStop.remaining(world, surface.down()) > 0) ci.cancel();
    }
}
