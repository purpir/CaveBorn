package ru.purpir.world;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.PillarBlock;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.command.FillBiomeCommand;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkGenerationSteps;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.feature.RandomFeatureConfig;
import net.minecraft.world.gen.feature.SimpleRandomFeatureConfig;
import ru.purpir.block.MapleBlocks;

import java.util.HashSet;
import java.util.Set;

public class RiverBridgeTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    @GameTest
    public void timberBeyondGenerationRegion(TestContext context) {
        var world = context.getWorld();
        var biomes = world.getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        var chunk = new ChunkPos(context.getAbsolutePos(new BlockPos(0, 0, 160)));
        var center = chunk.getCenterAtY(64);
        for (int x = -2; x <= 1; x++) world.getChunk(chunk.x + x, chunk.z);
        // The flat generator supplies plains. Mark the out-of-bounds chunk as taiga
        // so an accidental read of its stored biome produces spruce instead of oak.
        FillBiomeCommand.fillBiome(world, center.add(-40, -4, -4), center.add(-25, 4, 4),
            biomes.getOrThrow(BiomeKeys.TAIGA));
        FillBiomeCommand.fillBiome(world, center.add(-24, -4, -4), center.add(19, 4, 4),
            biomes.getOrThrow(BiomeKeys.RIVER));
        var start = center.west(22);
        var end = center.east(6);
        check(world.getBiome(start.west(5)).matchesKey(BiomeKeys.TAIGA), "Missing distant taiga");
        check(BridgeTimber.atBanks(world, chunk, start, end, Direction.EAST) == BridgeTimber.OAK,
            "Timber lookup read the chunk two steps west during generation");
        context.complete();
    }

    @GameTest
    public void inletOnOneBank(TestContext context) {
        var world = context.getWorld();
        var chunk = new ChunkPos(context.getAbsolutePos(new BlockPos(-80, 0, 0)));
        int y = context.getAbsolutePos(new BlockPos(0, 48, 0)).getY();
        var center = chunk.getCenterAtY(y);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) world.getChunk(chunk.x + x, chunk.z + z);
        // A wide river with a short notch in the north bank. Both ends of the
        // apparent east-west crossing would lead back to the same grassland.
        for (var pos : BlockPos.iterate(center.add(-23, -2, -22), center.add(22, 0, 22))) {
            int x = pos.getX() - center.getX(), z = pos.getZ() - center.getZ();
            boolean wet = z >= 3 || (z >= -6 && Math.abs(x) < 7);
            var block = wet && pos.getY() > y - 2 ? Blocks.WATER : Blocks.STONE;
            world.setBlockState(pos, block.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        FillBiomeCommand.fillBiome(world, center.add(-20, -4, -20), center.add(19, 3, 19),
            world.getRegistryManager().getOrThrow(RegistryKeys.BIOME).getOrThrow(BiomeKeys.RIVER));
        check(!BridgeVariant.INTACT.feature.tryCrossing(world, chunk, y, Random.create(1)), "Bridge along the same bank");
        context.complete();
    }

    @GameTest
    public void bridgeVariants(TestContext context) {
        var world = context.getWorld();
        var features = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        var selector = (RandomFeatureConfig) features.get(ModConfiguredFeatures.RIVER_BRIDGE_KEY).config();
        check(selector.features.size() == 1 && selector.features.getFirst().chance == 0.15f, "Damage chance");
        check(selector.defaultFeature.value().feature().value().feature() == BridgeVariant.INTACT.feature, "Default bridge");
        var damaged = selector.features.getFirst().feature.value().feature().value();
        var choices = ((SimpleRandomFeatureConfig) damaged.config()).features;
        check(choices.size() == BridgeVariant.values().length - 1, "Wrong number of damage patterns");

        // Cross a thawed river north to south, perpendicular to the frozen river test.
        var chunk = new ChunkPos(context.getAbsolutePos(new BlockPos(0, 0, 256)));
        var center = chunk.getCenterAtY(96);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) world.getChunk(chunk.x + x, chunk.z + z);
        FillBiomeCommand.fillBiome(world, center.add(-23, -4, -10), center.add(22, 4, 10),
            world.getRegistryManager().getOrThrow(RegistryKeys.BIOME).getOrThrow(BiomeKeys.RIVER));
        var owner = world.getChunk(center);
        var region = new ChunkRegion(world, null, ChunkGenerationSteps.GENERATION.get(ChunkStatus.FEATURES), owner) {
            @Override public int getSeaLevel() { return center.getY() + 1; }
            @Override public Chunk getChunk(int x, int z, ChunkStatus status, boolean create) {
                return world.getChunk(x, z);
            }
        };
        var footprints = new HashSet<Set<BlockPos>>();
        for (var variant : BridgeVariant.values()) {
            var key = ModConfiguredFeatures.registerKey(variant.id);
            var feature = features.get(key);
            check(feature.feature() == variant.feature, "Wrong generator for " + variant);
            check(choices.stream().anyMatch(entry -> entry.value().feature().value() == feature)
                == (variant != BridgeVariant.INTACT), "Wrong damage pool for " + variant);
            for (var pos : BlockPos.iterate(center.add(-23, -3, -13), center.add(22, 6, 13))) {
                int dy = pos.getY() - center.getY();
                boolean bank = Math.abs(pos.getZ() - center.getZ()) >= 12;
                var block = dy > 0 ? Blocks.AIR : bank || dy == -3 ? Blocks.STONE : Blocks.WATER;
                world.setBlockState(pos, block.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
            check(feature.generate(region, world.getChunkManager().getChunkGenerator(), Random.create(1), center),
                "Could not generate " + variant);
            check(FeatureLocations.nearest(owner, key.getValue(), center, null) != null, "Missing index for " + variant);
            var footprint = new HashSet<BlockPos>();
            var materials = new HashSet<Block>();
            for (var pos : BlockPos.iterate(center.add(-12, 1, -12), center.add(12, 6, 12))) {
                var state = world.getBlockState(pos);
                if (state.isAir()) continue;
                footprint.add(pos.toImmutable());
                materials.add(state.getBlock());
                if (state.isOf(Blocks.LANTERN) || state.isIn(BlockTags.WOODEN_FENCES)) {
                    check(!world.isAir(pos.down()), "Unsupported railing or light on " + variant);
                }
                if (variant == BridgeVariant.RUINED) check(pos.getY() == center.getY() + 1, "Surviving deck");
            }
            check(!footprint.isEmpty() && footprints.add(footprint), "Empty or duplicate bridge " + variant);
            switch (variant) {
                case NARROW_BEAM -> {
                    for (int z = -5; z <= 5; z++) {
                        int row = center.getZ() + z;
                        check(footprint.stream().anyMatch(p -> p.getZ() == row && p.getY() >= center.getY() + 3
                            && world.getBlockState(p).isIn(BlockTags.LOGS)), "Disconnected beam at " + z);
                    }
                }
                case FALLEN_TREE -> check(materials.contains(Blocks.OAK_LEAVES), "Missing crown");
                case BURNED -> check(materials.contains(Blocks.BASALT) && !materials.contains(Blocks.FIRE), "Scorch marks");
                case OVERGROWN -> check(materials.contains(Blocks.MOSS_CARPET) && materials.contains(Blocks.OAK_LEAVES),
                    "Missing vegetation");
            }
        }
        context.complete();
    }

    @GameTest
    public void crossing(TestContext context) {
        var world = context.getWorld();
        var biomes = world.getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        check(BridgeTimber.forBiome(biomes.getOrThrow(BiomeKeys.TAIGA)) == BridgeTimber.SPRUCE, "Taiga");
        check(BridgeTimber.forBiome(biomes.getOrThrow(BiomeKeys.BIRCH_FOREST)) == BridgeTimber.BIRCH, "Birch");
        check(BridgeTimber.forBiome(biomes.getOrThrow(BiomeKeys.CHERRY_GROVE)) == BridgeTimber.CHERRY, "Cherry");

        // The flat test world has sea level at its bottom. Build an isolated channel above the test arena.
        var chunk = new ChunkPos(context.getAbsolutePos(new BlockPos(80, 0, 0)));
        int y = context.getAbsolutePos(new BlockPos(0, 48, 0)).getY();
        var center = chunk.getCenterAtY(y);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) world.getChunk(chunk.x + x, chunk.z + z);
        for (var pos : BlockPos.iterate(center.add(-15, -3, -22), center.add(15, 1, 22))) {
            int dx = pos.getX() - center.getX();
            boolean shore = Math.abs(dx) >= 12;
            if (pos.getY() > y && dx < 12) continue;
            var block = shore || pos.getY() == y - 3 ? Blocks.STONE : pos.getY() == y ? Blocks.ICE : Blocks.WATER;
            world.setBlockState(pos, block.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        FillBiomeCommand.fillBiome(world, center.add(-19, -4, -15), center.add(19, 5, 15),
            biomes.getOrThrow(ModBiomes.MAPLE_FOREST));
        check(!BridgeVariant.INTACT.feature.tryCrossing(world, chunk, y, Random.create(1)), "Non-river crossing");
        FillBiomeCommand.fillBiome(world, center.add(-7, -4, -22), center.add(7, 5, 22),
            biomes.getOrThrow(BiomeKeys.FROZEN_RIVER));
        var wall = BlockPos.iterate(center.add(0, 2, -11), center.add(0, 7, 11));
        for (var pos : wall) world.setBlockState(pos, Blocks.BRICKS.getDefaultState(), Block.NOTIFY_LISTENERS);
        check(!BridgeVariant.INTACT.feature.tryCrossing(world, chunk, y, Random.create(1)), "Blocked route");
        check(!BridgeVariant.RUINED.feature.tryCrossing(world, chunk, y, Random.create(1)), "Ruins bypassed obstacle");
        for (var pos : BlockPos.iterate(center.add(-13, 1, -11), center.add(-1, 7, 11))) {
            check(world.isAir(pos), "Partial placement at " + pos);
        }
        for (var pos : wall) world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
        check(BridgeVariant.INTACT.feature.tryCrossing(world, chunk, y, Random.create(1)), "Frozen river with maple banks");

        int previousHeight = 0, previousLane = 0;
        for (int x = -12; x <= 12; x++) {
            int width = 0, height = 0, middle = 0;
            for (int z = -6; z <= 6; z++) {
                for (int dy = 7; dy >= 1; dy--) {
                    var state = world.getBlockState(center.add(x, dy, z));
                    if (state.isAir()) continue;
                    if (state.isOf(MapleBlocks.PLANKS) || state.isOf(MapleBlocks.SLAB)
                            || (state.isOf(MapleBlocks.STRIPPED_LOG) && state.get(PillarBlock.AXIS) == Direction.Axis.Z)) {
                        int top = dy * 2 - (state.isOf(MapleBlocks.SLAB) ? 1 : 0);
                        check(width == 0 || top == height, "Uneven deck");
                        if (++width == 2) middle = z;
                        height = top;
                    }
                    break;
                }
            }
            check(width == 3 && Math.abs(height - previousHeight) <= 1, "Broken ramp at " + x);
            check(Math.abs(middle - previousLane) <= 1, "Disconnected bend");
            if (x == 0) check(height >= 6 && Math.abs(middle) >= 2, "Missing arch or bend");
            previousHeight = height;
            previousLane = middle;
        }
        check(previousHeight == 3 && previousLane == 0, "Far landing");
        context.complete();
    }
}
