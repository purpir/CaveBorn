package ru.purpir.mixin;

import net.minecraft.block.AmethystClusterBlock;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.gen.feature.GeodeFeature;
import net.minecraft.world.gen.feature.GeodeFeatureConfig;
import net.minecraft.world.gen.feature.util.FeatureContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.city.MinersCity;

@Mixin(GeodeFeature.class)
public abstract class GeodeFeatureMixin {
    @Inject(method = "generate", at = @At("HEAD"), cancellable = true)
    private void caveborn$avoidMinersCity(FeatureContext<GeodeFeatureConfig> context,
                                         CallbackInfoReturnable<Boolean> result) {
        if (!(context.getWorld() instanceof ChunkRegion region)) return;
        GeodeFeatureConfig config = context.getConfig();
        if (config.layerConfig.innerBlocks.stream().noneMatch(s -> s.getBlock() instanceof AmethystClusterBlock)) return;

        // A bud can occupy a neighbour of the last block of the shell.
        BlockPos origin = context.getOrigin();
        int min = config.minGenOffset - 1, max = config.maxGenOffset + 1;
        BlockBox bounds = BlockBox.create(origin.add(min, min, min), origin.add(max, max, max));
        if (MinersCity.intersectsGeneration(region, bounds)) result.setReturnValue(false);
    }
}
