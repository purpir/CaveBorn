package ru.purpir.item;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import ru.purpir.block.CaveRopeBlock;
import ru.purpir.block.ModBlocks;
import ru.purpir.component.ModComponents;

import java.util.UUID;

public final class CaveRopeItem extends Item {
    public static final int LENGTH = 16;
    private static final int STEP_TICKS = 5;
    private static final int USE_TICKS = LENGTH * STEP_TICKS;

    public CaveRopeItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        if (player == null || !player.canModifyBlocks() || player.isSpectator()) return ActionResult.FAIL;
        World world = context.getWorld();
        BlockPos clicked = context.getBlockPos();
        ItemStack stack = context.getStack();
        UUID id = stack.get(ModComponents.ROPE_ID);
        if (world.getBlockState(clicked).isOf(ModBlocks.CAVE_ROPE)) {
            if (id == null || world instanceof ServerWorld server && !RopeState.get(server).matches(server, clicked, id)) {
                return ActionResult.FAIL;
            }
            player.setCurrentHand(context.getHand());
            return ActionResult.SUCCESS;
        }
        if (id != null || !world.canEntityModifyAt(player, clicked)) return ActionResult.FAIL;

        Direction face = context.getSide();
        if (face == Direction.UP) {
            // Clicking the top of a ledge hangs the rope over its nearest edge.
            var offset = context.getHitPos().subtract(clicked.toCenterPos());
            face = Math.abs(offset.x) + Math.abs(offset.z) < 0.001 ? player.getHorizontalFacing()
                : Direction.getFacing(offset.x, 0, offset.z);
        }
        if (!world.getBlockState(clicked).isSideSolidFullSquare(world, clicked, face)) return ActionResult.FAIL;
        return place(world, clicked.offset(face), face.getOpposite(), player, stack)
            ? ActionResult.SUCCESS : ActionResult.FAIL;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return USE_TICKS;
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (!(world instanceof ServerWorld server) || !(user instanceof PlayerEntity player)) return;
        int elapsed = USE_TICKS - remainingUseTicks;
        if (elapsed < STEP_TICKS || elapsed % STEP_TICKS != 0) return;

        UUID id = stack.get(ModComponents.ROPE_ID);
        RopeState ropes = RopeState.get(server);
        var hit = player.raycast(player.getBlockInteractionRange(), 1, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK
                || !ropes.matches(server, block.getBlockPos(), id)) {
            user.stopUsingItem();
            return;
        }
        BlockPos next = ropes.next(id);
        if (next == null || !place(world, next, Direction.DOWN, player, stack) || stack.isEmpty()) {
            user.stopUsingItem();
        }
    }

    private static boolean place(World world, BlockPos pos, Direction support, PlayerEntity player, ItemStack stack) {
        if (!world.isInBuildLimit(pos) || !world.getWorldBorder().contains(pos) || !world.isAir(pos)
                || !player.canModifyBlocks() || !world.canEntityModifyAt(player, pos)) return false;
        if (world instanceof ServerWorld server) {
            var state = ModBlocks.CAVE_ROPE.getDefaultState().with(CaveRopeBlock.SUPPORT, support);
            if (!server.setBlockState(pos, state, Block.NOTIFY_ALL) || !server.getBlockState(pos).isOf(ModBlocks.CAVE_ROPE)) {
                return false;
            }
            RopeState.get(server).addSegment(server, pos, stack);
            server.playSound(null, pos, SoundEvents.BLOCK_WOOL_PLACE, SoundCategory.BLOCKS, 0.8f, 1.1f);
        }
        return true;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerWorld world, Entity entity, EquipmentSlot slot) {
        UUID id = stack.get(ModComponents.ROPE_ID);
        if (id != null) RopeState.get(world).reconcile(stack, id);
    }
}
