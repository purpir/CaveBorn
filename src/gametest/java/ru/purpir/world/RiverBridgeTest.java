package ru.purpir.world;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.PillarBlock;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.FillBiomeCommand;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.biome.BiomeKeys;
import ru.purpir.block.MapleBlocks;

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
        check(!RiverBridgeFeature.tryCrossing(world, chunk, y, Random.create(1)), "Bridge along the same bank");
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
        check(!RiverBridgeFeature.tryCrossing(world, chunk, y, Random.create(1)), "Non-river crossing");
        FillBiomeCommand.fillBiome(world, center.add(-7, -4, -22), center.add(7, 5, 22),
            biomes.getOrThrow(BiomeKeys.FROZEN_RIVER));
        var wall = BlockPos.iterate(center.add(0, 2, -11), center.add(0, 7, 11));
        for (var pos : wall) world.setBlockState(pos, Blocks.BRICKS.getDefaultState(), Block.NOTIFY_LISTENERS);
        check(!RiverBridgeFeature.tryCrossing(world, chunk, y, Random.create(1)), "Blocked route");
        for (var pos : BlockPos.iterate(center.add(-13, 1, -11), center.add(-1, 7, 11))) {
            check(world.isAir(pos), "Partial placement at " + pos);
        }
        for (var pos : wall) world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
        check(RiverBridgeFeature.tryCrossing(world, chunk, y, Random.create(1)), "Frozen river with maple banks");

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
