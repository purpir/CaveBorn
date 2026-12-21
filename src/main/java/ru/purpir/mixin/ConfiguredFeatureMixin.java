package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import ru.purpir.world.FeatureLocations;

@Mixin(ConfiguredFeature.class)
public abstract class ConfiguredFeatureMixin {
    @WrapMethod(method = "generate")
    private boolean caveborn$trackConfigured(StructureWorldAccess world, ChunkGenerator generator, Random random,
                                             BlockPos pos, Operation<Boolean> generate) {
        if (!(world instanceof ChunkRegion region)) return generate.call(world, generator, random, pos);
        var locations = ((FeatureLocations.Region) region).caveborn$locations();
        BlockPos previous = locations.begin();
        boolean success = false;
        try {
            success = generate.call(world, generator, random, pos);
            return success;
        } finally {
            locations.finish(region, (ConfiguredFeature<?, ?>) (Object) this, previous, success);
        }
    }
}
