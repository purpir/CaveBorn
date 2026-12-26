package ru.purpir.util;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.util.Identifier;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

public final class WallManager {
    private static final float HORIZONTAL_PITCH_THRESHOLD = 55.0F;
    private static final Codec<WallBlock> BLOCK = RecordCodecBuilder.create(i -> i.group(
        BlockState.CODEC.fieldOf("wall").forGetter(WallBlock::wallState),
        BlockState.CODEC.fieldOf("previous").forGetter(WallBlock::previousState),
        Codec.LONG.fieldOf("expires").forGetter(WallBlock::removeAt),
        Codec.BOOL.fieldOf("breakable").forGetter(WallBlock::breakable)
    ).apply(i, WallBlock::new));
    private static final AttachmentType<Map<BlockPos, WallBlock>> WALLS = AttachmentRegistry.create(
        Identifier.of("caveborn", "temporary_walls"), b -> b.persistent(Codec.unboundedMap(
            Codec.STRING.xmap(s -> BlockPos.fromLong(Long.parseLong(s)), p -> Long.toString(p.asLong())), BLOCK)));

    private WallManager() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(WallManager::tickWorld);
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> canBreak(world, pos));
    }

    public static void createFromPlayerLook(PlayerEntity player, World world, BlockState wallState, int width, int height, int depth,
                                            boolean temporary, int secondsToDisappear, boolean breakable) {
        if (world.isClient()) {
            return;
        }

        var walls = new HashMap<>(world.getAttachedOrElse(WALLS, Map.of()));
        float pitch = player.getPitch();
        if (Math.abs(pitch) >= HORIZONTAL_PITCH_THRESHOLD) {
            createHorizontal(player, world, wallState, width, height, depth, pitch < 0, temporary, secondsToDisappear, breakable, walls);
        } else {
            createVertical(player, world, wallState, width, height, depth, temporary, secondsToDisappear, breakable, walls);
        }
        if (!walls.isEmpty()) world.setAttached(WALLS, walls);
    }

    public static boolean canBreak(World world, BlockPos pos) {
        WallBlock wallBlock = world.getAttachedOrElse(WALLS, Map.of()).get(pos);
        return wallBlock == null || wallBlock.breakable() || world.getBlockState(pos) != wallBlock.wallState();
    }

    private static void createVertical(PlayerEntity player, World world, BlockState wallState, int width, int height, int depth,
                                       boolean temporary, int secondsToDisappear, boolean breakable, Map<BlockPos, WallBlock> walls) {
        Direction facing = player.getHorizontalFacing();
        BlockPos startPos = player.getBlockPos().offset(facing, 2);
        int halfWidth = width / 2;

        for (int side = -halfWidth; side <= halfWidth; side++) {
            for (int y = 0; y < height; y++) {
                for (int layer = 0; layer < depth; layer++) {
                    BlockPos pos;
                    if (facing == Direction.NORTH || facing == Direction.SOUTH) {
                        pos = startPos.add(side, y, layer * facing.getOffsetZ());
                    } else {
                        pos = startPos.add(layer * facing.getOffsetX(), y, side);
                    }
                    placeWallBlock(world, pos, wallState, temporary, secondsToDisappear, breakable, walls);
                }
            }
        }
    }

    private static void createHorizontal(PlayerEntity player, World world, BlockState wallState, int width, int height, int depth,
                                         boolean above, boolean temporary, int secondsToDisappear, boolean breakable, Map<BlockPos, WallBlock> walls) {
        Direction facing = player.getHorizontalFacing();
        Direction right = facing.rotateYClockwise();
        BlockPos center = player.getBlockPos().offset(facing, 2).offset(above ? Direction.UP : Direction.DOWN, 2);
        int halfWidth = width / 2;
        int halfHeight = height / 2;
        int yDirection = above ? 1 : -1;

        for (int x = -halfWidth; x <= halfWidth; x++) {
            for (int z = -halfHeight; z <= halfHeight; z++) {
                for (int layer = 0; layer < depth; layer++) {
                    BlockPos pos = center
                        .offset(right, x)
                        .offset(facing, z)
                        .offset(Direction.UP, layer * yDirection);
                    placeWallBlock(world, pos, wallState, temporary, secondsToDisappear, breakable, walls);
                }
            }
        }
    }

    private static void placeWallBlock(World world, BlockPos pos, BlockState wallState, boolean temporary, int secondsToDisappear, boolean breakable, Map<BlockPos, WallBlock> walls) {
        BlockState previousState = world.getBlockState(pos);
        if (!previousState.isReplaceable()) {
            return;
        }

        if (!world.setBlockState(pos, wallState)) return;
        long removeAt = temporary ? world.getTime() + Math.max(1, secondsToDisappear) * 20L : -1L;
        walls.put(pos.toImmutable(), new WallBlock(wallState, previousState, removeAt, breakable));
    }

    private static void tickWorld(ServerWorld world) {
        var walls = world.getAttached(WALLS);
        if (walls == null) return;
        Map<BlockPos, WallBlock> remaining = null;
        for (var entry : walls.entrySet()) {
            var wall = entry.getValue();
            var pos = entry.getKey();
            if (wall.removeAt() < 0 || world.getTime() < wall.removeAt() || !world.isChunkLoaded(pos)) continue;
            if (world.getBlockState(pos) == wall.wallState()) world.setBlockState(pos, wall.previousState());
            if (remaining == null) remaining = new HashMap<>(walls);
            remaining.remove(pos);
        }
        if (remaining == null) return;
        if (remaining.isEmpty()) world.removeAttached(WALLS);
        else world.setAttached(WALLS, remaining);
    }

    private record WallBlock(BlockState wallState, BlockState previousState, long removeAt, boolean breakable) {
    }
}
