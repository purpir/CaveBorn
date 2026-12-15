package ru.purpir.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.LeavesBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import ru.purpir.block.entity.LaserTransmitterBlockEntity;
import ru.purpir.block.entity.ModBlockEntities;

public class LaserTransmitterBlock extends BlockWithEntity {
    public static final MapCodec<LaserTransmitterBlock> CODEC = createCodec(LaserTransmitterBlock::new);
    public static final EnumProperty<Direction> FACING = Properties.FACING;
    public static final EnumProperty<LaserTransmitterMode> MODE = EnumProperty.of("mode", LaserTransmitterMode.class);
    public static final IntProperty POWER = Properties.POWER;

    public LaserTransmitterBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState()
            .with(FACING, Direction.NORTH)
            .with(MODE, LaserTransmitterMode.INPUT)
            .with(POWER, 0));
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() { return CODEC; }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, MODE, POWER);
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Override
    public BlockState getPlacementState(ItemPlacementContext context) {
        Direction look = context.getPlayerLookDirection();
        Direction facing = look.getAxis().isVertical() ? look : look.getOpposite();
        return getDefaultState().with(FACING, facing);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new LaserTransmitterBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.LASER_TRANSMITTER) return null;
        return (tickerWorld, pos, tickerState, entity) ->
            LaserTransmitterBlockEntity.tick(tickerWorld, pos, tickerState, (LaserTransmitterBlockEntity) entity);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient()) {
            world.setBlockState(pos, state.with(MODE,
                state.get(MODE) == LaserTransmitterMode.INPUT ? LaserTransmitterMode.OUTPUT : LaserTransmitterMode.INPUT)
                .with(POWER, 0), Block.NOTIFY_ALL);
            world.updateNeighborsAlways(pos, this, null);
        }
        return ActionResult.SUCCESS;
    }

    public static boolean isPassThrough(BlockState state) {
        if (state.isIn(net.minecraft.registry.tag.BlockTags.LEAVES) || state.getBlock() instanceof LeavesBlock) return true;
        String path = Registries.BLOCK.getId(state.getBlock()).getPath();
        return path.contains("glass");
    }

    @Override
    public boolean emitsRedstonePower(BlockState state) {
        return state.get(MODE) == LaserTransmitterMode.OUTPUT;
    }

    @Override
    protected int getWeakRedstonePower(BlockState state, BlockView world, BlockPos pos, Direction direction) {
        return state.get(MODE) == LaserTransmitterMode.OUTPUT
            && direction == state.get(FACING) ? state.get(POWER) : 0;
    }

    @Override
    protected int getStrongRedstonePower(BlockState state, BlockView world, BlockPos pos, Direction direction) {
        return getWeakRedstonePower(state, world, pos, direction);
    }

    public static int readInputPower(World world, BlockPos pos, Direction facing) {
        return world.getReceivedRedstonePower(pos);
    }

    public static boolean acceptsBeam(BlockState state, Direction sourceDirection) {
        if (!(state.getBlock() instanceof LaserTransmitterBlock)
            || state.get(MODE) != LaserTransmitterMode.OUTPUT) return false;
        Direction targetDirection = state.get(FACING);
        return targetDirection == sourceDirection.getOpposite()
            || (sourceDirection.getAxis().isVertical() && targetDirection.getAxis() == sourceDirection.getAxis());
    }
}
