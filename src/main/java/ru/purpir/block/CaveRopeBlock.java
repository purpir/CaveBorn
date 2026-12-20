package ru.purpir.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.tick.ScheduledTickView;
import ru.purpir.item.RopeState;

import java.util.Map;

public final class CaveRopeBlock extends Block {
    private static final MapCodec<CaveRopeBlock> CODEC = createCodec(CaveRopeBlock::new);
    // DOWN denotes the free-hanging segments below the knot.
    public static final EnumProperty<Direction> SUPPORT = EnumProperty.of("support", Direction.class);
    private static final VoxelShape SHAPE = createCuboidShape(5, 0, 5, 11, 16, 11);
    private static final Map<Direction, VoxelShape> SIDE_SHAPES = VoxelShapes.createHorizontalFacingShapeMap(
        VoxelShapes.union(SHAPE, createCuboidShape(5, 10, 0, 11, 15, 5)));

    public CaveRopeBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(SUPPORT, Direction.DOWN));
    }

    @Override
    protected MapCodec<CaveRopeBlock> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(SUPPORT);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SIDE_SHAPES.getOrDefault(state.get(SUPPORT), SHAPE);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, WorldView world, ScheduledTickView ticks,
            BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, Random random) {
        if (direction == state.get(SUPPORT) && direction != Direction.DOWN
                && !neighbor.isSideSolidFullSquare(world, neighborPos, direction.getOpposite())) {
            return Blocks.AIR.getDefaultState();
        }
        return state;
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (world instanceof ServerWorld server) RopeState.get(server).detach(server, pos, player);
        return super.onBreak(world, pos, state, player);
    }

    @Override
    protected void onStateReplaced(BlockState state, ServerWorld world, BlockPos pos, boolean moved) {
        RopeState.get(world).detach(world, pos, null);
        super.onStateReplaced(state, world, pos, moved);
    }
}
