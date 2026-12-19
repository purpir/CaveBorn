package ru.purpir.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.item.ChalkMark;

@Mixin(WorldChunk.class)
abstract class ChalkChunkMixin {
    // Includes explosions, pistons and commands, even when neighbor notifications are suppressed.
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void caveborn$removeUnsupportedMarks(BlockPos pos, BlockState state, int flags,
                                                 CallbackInfoReturnable<BlockState> result) {
        var chunk = (WorldChunk) (Object) this;
        if (result.getReturnValue() != null && !chunk.getWorld().isClient()) {
            ChalkMark.onBlockChanged(chunk, pos, result.getReturnValue(), state);
        }
    }
}
