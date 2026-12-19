package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.light.ChunkBlockLightProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ru.purpir.client.render.FireflyParticles;

@Mixin(ChunkBlockLightProvider.class)
abstract class FireflyLightingMixin implements FireflyParticles.Lighting {
    // Per world, populated only by client swarms. Two swarms may share the same block.
    @Unique private final Long2IntOpenHashMap caveborn$swarms = new Long2IntOpenHashMap();

    @Override
    public void caveborn$moveLight(BlockPos from, BlockPos to) {
        if (from != null && caveborn$swarms.addTo(from.asLong(), -1) == 1) {
            caveborn$swarms.remove(from.asLong());
            checkBlock(from);
        }
        if (to != null && caveborn$swarms.addTo(to.asLong(), 1) == 0) checkBlock(to);
    }

    @ModifyExpressionValue(method = "getLightSourceLuminance", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/block/BlockState;getLuminance()I"))
    private int caveborn$swarmLight(int original, long pos) {
        return !caveborn$swarms.isEmpty() && caveborn$swarms.containsKey(pos) ? Math.max(original, LEVEL) : original;
    }
}
