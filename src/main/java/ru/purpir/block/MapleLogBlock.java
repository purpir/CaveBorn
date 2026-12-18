package ru.purpir.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.BlockState;
import net.minecraft.block.PillarBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import ru.purpir.item.ModItems;

public final class MapleLogBlock extends PillarBlock {
    private static final MapCodec<MapleLogBlock> CODEC = createCodec(MapleLogBlock::new);

    public MapleLogBlock(Settings settings) {
        super(settings);
    }

    @Override
    public MapCodec<MapleLogBlock> getCodec() {
        return CODEC;
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos,
                                         PlayerEntity player, Hand hand, BlockHitResult hit) {
        ItemStack knife = player.getOffHandStack();
        if (hand != Hand.MAIN_HAND || !stack.isOf(Items.GLASS_BOTTLE) || !knife.isOf(ModItems.ZINC_KNIFE)) {
            return super.onUseWithItem(stack, state, world, pos, player, hand, hit);
        }
        if (!world.isClient()) {
            player.setStackInHand(hand, ItemUsage.exchangeStack(stack, player, new ItemStack(ModItems.MAPLE_SAP)));
            knife.damage(1, player, Hand.OFF_HAND);
            world.playSound(null, pos, SoundEvents.ITEM_AXE_STRIP, SoundCategory.BLOCKS, 0.55f, 1.25f);
            world.playSound(null, pos, SoundEvents.ITEM_BOTTLE_FILL, SoundCategory.BLOCKS, 0.8f, 0.95f);
        }
        return ActionResult.SUCCESS;
    }
}
