package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.item.ModItems;

public class SolarHornFlintTest {
    private static ItemStack infused(ItemStack stack) {
        var result = SolarInfusionSystem.infuseSword(stack, new ItemStack(ModItems.SOLAR_CRYSTAL));
        if (result.isEmpty() || !SolarInfusionSystem.isInfused(result)
                || !SolarInfusionSystem.hasDedicatedInfusionContent(result)
                || SolarInfusionSystem.getAdditionalDamage(result) != 0.0F) {
            throw new AssertionError("Invalid infusion for " + stack);
        }
        return result;
    }

    @GameTest
    public void flint(TestContext context) {
        var world = context.getWorld();
        var player = context.createMockCreativeServerPlayerInWorld();
        player.changeGameMode(GameMode.SURVIVAL);
        var fireRule = world.getGameRules().get(GameRules.DO_FIRE_TICK);
        boolean previous = fireRule.get();
        try {
            fireRule.set(true, world.getServer());
            var start = context.getAbsolutePos(new BlockPos(1, 60, 1));
            verifyFlint(context, player, new ItemStack(Items.FLINT_AND_STEEL), start, 1);
            verifyFlint(context, player, infused(new ItemStack(Items.FLINT_AND_STEEL)), start.east(3), 7);
            fireRule.set(false, world.getServer());
            verifyFlint(context, player, infused(new ItemStack(Items.FLINT_AND_STEEL)), start.east(6), 7);
        } finally {
            fireRule.set(previous, world.getServer());
        }
        context.complete();
    }

    private static void verifyFlint(TestContext context, net.minecraft.server.network.ServerPlayerEntity player,
                                    ItemStack stack, BlockPos start, int count) {
        var world = context.getWorld();
        // Clear isolated fixtures at the end so fire never reaches other tests.
        for (int i = 0; i < 8; i++) {
            world.setBlockState(start.south(i), Blocks.OAK_PLANKS.getDefaultState());
            world.setBlockState(start.south(i).up(), Blocks.AIR.getDefaultState());
        }
        player.refreshPositionAfterTeleport(start.north().up().toBottomCenterPos());
        player.setYaw(0);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        var hit = new BlockHitResult(start.toCenterPos().add(0, 0.5, 0), Direction.UP, start, false);
        try {
            if (!Items.FLINT_AND_STEEL.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted()
                    || stack.getDamage() != 1) throw new AssertionError("Flint use or durability failed");
            for (int i = 0; i < 8; i++) {
                if (world.getBlockState(start.south(i).up()).isOf(Blocks.FIRE) != (i < count)
                        || !world.getBlockState(start.south(i)).isOf(Blocks.OAK_PLANKS)) {
                    throw new AssertionError("Wrong fire line at position " + i + " expected " + count);
                }
            }
        } finally {
            for (int i = 0; i < 8; i++) {
                world.setBlockState(start.south(i).up(), Blocks.AIR.getDefaultState());
                world.setBlockState(start.south(i), Blocks.AIR.getDefaultState());
            }
        }
    }
}
