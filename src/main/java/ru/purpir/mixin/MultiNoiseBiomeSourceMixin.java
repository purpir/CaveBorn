package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.biome.source.MultiNoiseBiomeSource;
import net.minecraft.world.biome.source.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.purpir.world.ModBiomes;

@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin {
    // Climate depth is relative to terrain and can be high inside mountains.
    // Check the actual biome Y (four blocks per sample) to stay below Y=0.
    @ModifyExpressionValue(method = "getBiome", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/biome/source/util/MultiNoiseUtil$MultiNoiseSampler;sample(III)Lnet/minecraft/world/biome/source/util/MultiNoiseUtil$NoiseValuePoint;"))
    private MultiNoiseUtil.NoiseValuePoint caveborn$labyrinths(MultiNoiseUtil.NoiseValuePoint point,
                                                               int x, int y, int z) {
        if (y < BiomeCoords.fromBlock(ModBiomes.LABYRINTH_MIN_Y)
                || y > BiomeCoords.fromBlock(ModBiomes.LABYRINTH_MAX_Y)
                || point.continentalnessNoise() < MultiNoiseUtil.toLong(-0.1f)
                || point.continentalnessNoise() > MultiNoiseUtil.toLong(0.5f)
                || point.erosionNoise() < MultiNoiseUtil.toLong(-0.22f)
                || point.erosionNoise() > MultiNoiseUtil.toLong(0.34f)
                || point.humidityNoise() > MultiNoiseUtil.toLong(0.3f)
                || Math.abs(point.temperatureNoise()) < MultiNoiseUtil.toLong(0.38f)) return point;
        if (!((MultiNoiseBiomeSource) (Object) this).matchesInstance(MultiNoiseBiomeSourceParameterLists.OVERWORLD)) {
            return point;
        }
        return ModBiomes.LABYRINTH_POINT;
    }
}
