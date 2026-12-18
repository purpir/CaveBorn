package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.util.Pair;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.minecraft.world.biome.source.util.VanillaBiomeParameters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.world.ModBiomes;

import java.util.function.Consumer;

@Mixin(VanillaBiomeParameters.class)
public class VanillaBiomeParametersMixin {

    // Reserve a single terrain band within ordinary forest. Replacing the
    // entry avoids competing with an overlapping vanilla climate point at distance zero.
    @ModifyReturnValue(method = "getRegularBiome", at = @At("RETURN"))
    private RegistryKey<Biome> caveborn$mapleForest(RegistryKey<Biome> biome, int temperature, int humidity,
                                                     MultiNoiseUtil.ParameterRange weirdness) {
        if (biome.equals(BiomeKeys.FOREST) && weirdness.min() >= MultiNoiseUtil.toLong(-0.57f)
                && weirdness.max() <= MultiNoiseUtil.toLong(-0.39f)) {
            return ModBiomes.MAPLE_FOREST;
        }
        return biome;
    }

    @Inject(method = "writeOverworldBiomeParameters", at = @At("TAIL"))
    private void caveborn$addBiomes(
            Consumer<Pair<MultiNoiseUtil.NoiseHypercube, RegistryKey<Biome>>> parameters,
            CallbackInfo ci) {
        add(parameters, ModBiomes.AMETHYST_PLAINS, 0.10f, 0.42f, -0.35f, 0.05f, 0.18f, 0.48f, -0.35f, 0.10f, -0.25f, 0.20f);
        add(parameters, ModBiomes.AMETHYST_PLAINS, 0.25f, 0.58f, -0.50f, -0.12f, 0.36f, 0.68f, -0.55f, -0.18f, 0.25f, 0.58f);
        // Keep the biome in the Overworld preset (including /locate and feature sorting).
        parameters.accept(Pair.of(ModBiomes.LABYRINTH_PARAMETERS, ModBiomes.DEEP_CAVE_LABYRINTHS));
    }

    private static void add(Consumer<Pair<MultiNoiseUtil.NoiseHypercube, RegistryKey<Biome>>> parameters,
                            RegistryKey<Biome> biome,
                            float minTemperature, float maxTemperature,
                            float minHumidity, float maxHumidity,
                            float minContinentalness, float maxContinentalness,
                            float minErosion, float maxErosion,
                            float minWeirdness, float maxWeirdness) {
        parameters.accept(Pair.of(
            MultiNoiseUtil.createNoiseHypercube(
                MultiNoiseUtil.ParameterRange.of(minTemperature, maxTemperature),
                MultiNoiseUtil.ParameterRange.of(minHumidity, maxHumidity),
                MultiNoiseUtil.ParameterRange.of(minContinentalness, maxContinentalness),
                MultiNoiseUtil.ParameterRange.of(minErosion, maxErosion),
                MultiNoiseUtil.ParameterRange.of(0.0f),
                MultiNoiseUtil.ParameterRange.of(minWeirdness, maxWeirdness),
                0.0f
            ),
            biome
        ));
    }
}
