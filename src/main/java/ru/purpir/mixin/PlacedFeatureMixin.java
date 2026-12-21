package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.feature.PlacedFeature;
import org.spongepowered.asm.mixin.Mixin;
import ru.purpir.world.FeatureLocations;

@Mixin(PlacedFeature.class)
public abstract class PlacedFeatureMixin {
    @WrapMethod(method = "generate(Lnet/minecraft/world/gen/feature/FeaturePlacementContext;Lnet/minecraft/util/math/random/Random;Lnet/minecraft/util/math/BlockPos;)Z")
    private boolean caveborn$trackPlaced(FeaturePlacementContext context, Random random, BlockPos pos,
                                         Operation<Boolean> generate) {
        if (!(context.getWorld() instanceof FeatureLocations.Region region)) return generate.call(context, random, pos);
        var locations = region.caveborn$locations();
        var previous = locations.swapPlaced((PlacedFeature) (Object) this);
        try {
            return generate.call(context, random, pos);
        } finally {
            locations.swapPlaced(previous);
        }
    }
}
