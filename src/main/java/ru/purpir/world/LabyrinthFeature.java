package ru.purpir.world;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;
import ru.purpir.city.MinersCity;

final class LabyrinthFeature extends Feature<DefaultFeatureConfig> {
    LabyrinthFeature() {
        super(DefaultFeatureConfig.CODEC);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
        var world = context.getWorld();
        ChunkPos chunk = new ChunkPos(context.getOrigin());
        int x0 = chunk.getStartX(), z0 = chunk.getStartZ();
        if (MinersCity.intersectsGeneration(world, new BlockBox(x0, ModBiomes.LABYRINTH_MIN_Y, z0,
                x0 + 15, ModBiomes.LABYRINTH_MAX_Y, z0 + 15))) {
            return false;
        }

        var pos = new BlockPos.Mutable();
        boolean[] carved = {false};
        new LabyrinthLayout(world.getSeed(), x0, z0, (x, y, z, height) -> {
            for (int h = 0; h < height; h++) {
                pos.set(x, y + h, z);
                var state = world.getBlockState(pos);
                if (!state.isIn(BlockTags.BASE_STONE_OVERWORLD) && !state.isOf(Blocks.GRAVEL)) continue;
                if (!world.getBiome(pos).matchesKey(ModBiomes.DEEP_CAVE_LABYRINTHS)) continue;
                carved[0] |= world.setBlockState(pos, Blocks.CAVE_AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
        }).generate();
        return carved[0];
    }
}
