package ru.purpir.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.block.NeighborUpdater;
import net.minecraft.world.block.WireOrientation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.event.TimeStop;

@Mixin(NeighborUpdater.class)
interface TimeStopNeighborMixin {
    @Inject(method = "tryNeighborUpdate", at = @At("HEAD"), cancellable = true)
    private static void caveborn$delaySignal(World world, BlockState state, BlockPos pos, Block source,
                                            WireOrientation orientation, boolean notify, CallbackInfo ci) {
        if (TimeStop.deferNeighbor(world, pos, source, orientation, notify)) ci.cancel();
    }
}
