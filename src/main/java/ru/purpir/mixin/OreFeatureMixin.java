package ru.purpir.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.world.FeatureLocations;

@Mixin(OreFeature.class)
public abstract class OreFeatureMixin {
    // Veins write directly into the section, bypassing ChunkRegion.setBlockState.
    @Inject(method = "generateVeinPart", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/chunk/ChunkSection;setBlockState(IIILnet/minecraft/block/BlockState;Z)Lnet/minecraft/block/BlockState;"))
    private void caveborn$recordOre(CallbackInfoReturnable<Boolean> result,
                                     @Local(argsOnly = true) StructureWorldAccess world, @Local BlockPos.Mutable pos) {
        if (world instanceof FeatureLocations.Region region) region.caveborn$locations().block(pos);
    }
}
