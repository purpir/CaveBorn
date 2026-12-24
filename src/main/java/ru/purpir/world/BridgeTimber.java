package ru.purpir.world;

import net.minecraft.block.Block;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.WorldView;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.biome.source.BiomeCoords;
import ru.purpir.block.MapleBlocks;

import static net.minecraft.block.Blocks.*;

enum BridgeTimber {
    OAK(OAK_LOG, STRIPPED_OAK_LOG, OAK_PLANKS, OAK_SLAB, OAK_FENCE, OAK_STAIRS, OAK_LEAVES),
    SPRUCE(SPRUCE_LOG, STRIPPED_SPRUCE_LOG, SPRUCE_PLANKS, SPRUCE_SLAB, SPRUCE_FENCE, SPRUCE_STAIRS, SPRUCE_LEAVES),
    BIRCH(BIRCH_LOG, STRIPPED_BIRCH_LOG, BIRCH_PLANKS, BIRCH_SLAB, BIRCH_FENCE, BIRCH_STAIRS, BIRCH_LEAVES),
    DARK_OAK(DARK_OAK_LOG, STRIPPED_DARK_OAK_LOG, DARK_OAK_PLANKS, DARK_OAK_SLAB, DARK_OAK_FENCE, DARK_OAK_STAIRS, DARK_OAK_LEAVES),
    PALE_OAK(PALE_OAK_LOG, STRIPPED_PALE_OAK_LOG, PALE_OAK_PLANKS, PALE_OAK_SLAB, PALE_OAK_FENCE, PALE_OAK_STAIRS, PALE_OAK_LEAVES),
    ACACIA(ACACIA_LOG, STRIPPED_ACACIA_LOG, ACACIA_PLANKS, ACACIA_SLAB, ACACIA_FENCE, ACACIA_STAIRS, ACACIA_LEAVES),
    JUNGLE(JUNGLE_LOG, STRIPPED_JUNGLE_LOG, JUNGLE_PLANKS, JUNGLE_SLAB, JUNGLE_FENCE, JUNGLE_STAIRS, JUNGLE_LEAVES),
    MANGROVE(MANGROVE_LOG, STRIPPED_MANGROVE_LOG, MANGROVE_PLANKS, MANGROVE_SLAB, MANGROVE_FENCE, MANGROVE_STAIRS, MANGROVE_LEAVES),
    CHERRY(CHERRY_LOG, STRIPPED_CHERRY_LOG, CHERRY_PLANKS, CHERRY_SLAB, CHERRY_FENCE, CHERRY_STAIRS, CHERRY_LEAVES),
    MAPLE(MapleBlocks.LOG, MapleBlocks.STRIPPED_LOG, MapleBlocks.PLANKS, MapleBlocks.SLAB, MapleBlocks.FENCE, MapleBlocks.STAIRS, MapleBlocks.LEAVES);

    final Block log, beam, planks, slab, fence, stairs, leaves;

    BridgeTimber(Block log, Block beam, Block planks, Block slab, Block fence, Block stairs, Block leaves) {
        this.log = log;
        this.beam = beam;
        this.planks = planks;
        this.slab = slab;
        this.fence = fence;
        this.stairs = stairs;
        this.leaves = leaves;
    }

    // River biomes often extend past the waterline. Search inland on both shores.
    static BridgeTimber atBanks(WorldView world, ChunkPos chunk, BlockPos start, BlockPos end, Direction along) {
        // Features can only read biome data in the surrounding 3x3 chunks. Check the
        // actual sample after biome blending, which may cross a chunk boundary.
        var biomes = world.getBiomeAccess().withSource((x, y, z) ->
            chunk.getChebyshevDistance(BiomeCoords.toChunk(x), BiomeCoords.toChunk(z)) <= 1
                ? world.getBiomeForNoiseGen(x, y, z)
                : world.getGeneratorStoredBiome(x, y, z));
        for (int distance = 1; distance <= 21; distance += 4) {
            var first = biomes.getBiome(start.offset(along, -distance));
            if (isLand(first)) return forBiome(first);
            var second = biomes.getBiome(end.offset(along, distance));
            if (isLand(second)) return forBiome(second);
        }
        return biomes.getBiome(start).matchesKey(BiomeKeys.FROZEN_RIVER) ? SPRUCE : OAK;
    }

    private static boolean isLand(RegistryEntry<Biome> biome) {
        return !biome.isIn(BiomeTags.IS_RIVER) && !biome.isIn(BiomeTags.IS_OCEAN)
            && !biome.isIn(BiomeTags.IS_BEACH) && !biome.matchesKey(BiomeKeys.STONY_SHORE);
    }

    static BridgeTimber forBiome(RegistryEntry<Biome> biome) {
        if (biome.matchesKey(ModBiomes.MAPLE_FOREST)) return MAPLE;
        if (biome.matchesKey(BiomeKeys.CHERRY_GROVE)) return CHERRY;
        if (biome.matchesKey(BiomeKeys.DARK_FOREST)) return DARK_OAK;
        if (biome.matchesKey(BiomeKeys.PALE_GARDEN)) return PALE_OAK;
        if (biome.matchesKey(BiomeKeys.MANGROVE_SWAMP)) return MANGROVE;
        if (biome.matchesKey(BiomeKeys.BIRCH_FOREST) || biome.matchesKey(BiomeKeys.OLD_GROWTH_BIRCH_FOREST)) return BIRCH;
        if (biome.isIn(BiomeTags.IS_JUNGLE)) return JUNGLE;
        if (biome.isIn(BiomeTags.IS_SAVANNA) || biome.isIn(BiomeTags.IS_BADLANDS)
                || biome.matchesKey(BiomeKeys.DESERT)) return ACACIA;
        if (biome.isIn(BiomeTags.IS_TAIGA) || biome.value().getTemperature() < 0.3f) return SPRUCE;
        return OAK;
    }
}
