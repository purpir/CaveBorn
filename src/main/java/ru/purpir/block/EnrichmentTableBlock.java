package ru.purpir.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import ru.purpir.block.entity.EnrichmentTableBlockEntity;
import ru.purpir.block.entity.ModBlockEntities;

public class EnrichmentTableBlock extends BlockWithEntity {
    private static final MapCodec<EnrichmentTableBlock> CODEC = createCodec(EnrichmentTableBlock::new);
    private static final VoxelShape SHAPE = VoxelShapes.union(
        Block.createCuboidShape(0, 0, 0, 16, 3, 16),
        Block.createCuboidShape(3, 3, 3, 13, 12, 13),
        Block.createCuboidShape(0, 12, 0, 16, 16, 16));

    public EnrichmentTableBlock(Settings settings) {
        super(settings);
    }

    @Override protected MapCodec<EnrichmentTableBlock> getCodec() { return CODEC; }
    @Override protected BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new EnrichmentTableBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient() ? null : validateTicker(type, ModBlockEntities.ENRICHMENT_TABLE, EnrichmentTableBlockEntity::tick);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient() && world.getBlockEntity(pos) instanceof EnrichmentTableBlockEntity table) {
            player.openHandledScreen(table);
        }
        return ActionResult.SUCCESS;
    }
}
