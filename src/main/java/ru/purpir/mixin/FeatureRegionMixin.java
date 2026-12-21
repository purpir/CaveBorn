package ru.purpir.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.world.FeatureLocations;

@Mixin(ChunkRegion.class)
public abstract class FeatureRegionMixin implements FeatureLocations.Region {
    @Shadow @Final private Chunk centerPos;
    @Unique private FeatureLocations caveborn$recorder;

    @Override
    public FeatureLocations caveborn$locations() {
        if (caveborn$recorder == null) caveborn$recorder = new FeatureLocations(centerPos);
        return caveborn$recorder;
    }

    @Inject(method = "setBlockState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/world/ServerWorld;onBlockStateChanged(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/block/BlockState;)V"))
    private void caveborn$recordBlock(BlockPos pos, BlockState state, int flags, int depth,
                                      CallbackInfoReturnable<Boolean> result, @Local(ordinal = 1) BlockState previous) {
        if (caveborn$recorder != null && previous != state) caveborn$recorder.block(pos);
    }
}
