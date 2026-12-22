package ru.purpir.engineering;

import net.minecraft.block.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.*;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.*;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

public final class BenchBlock extends Block {
    private static final VoxelShape OUTLINE=VoxelShapes.union(
        createCuboidShape(0,0,0,16,12.6,16),createCuboidShape(1,12.6,1,15,16,4.9),
        createCuboidShape(1,12.6,8.5,5,15,15.65));
    @Override protected VoxelShape getOutlineShape(BlockState state,BlockView world,BlockPos pos,ShapeContext context) {
        return OUTLINE;
    }
    public BenchBlock(Settings settings) { super(settings); }

    @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient()) player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
            (id,inv,user) -> new BenchHandler(id,inv,ScreenHandlerContext.create(world,pos)),getName()));
        return ActionResult.SUCCESS;
    }
}
