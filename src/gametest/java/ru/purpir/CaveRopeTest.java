package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import ru.purpir.block.ModBlocks;
import ru.purpir.component.ModComponents;
import ru.purpir.item.ModItems;

import java.util.stream.IntStream;

public class CaveRopeTest {
    private static void check(boolean ok, String description) {
        if (!ok) throw new IllegalStateException(description);
    }

    private static boolean use(PlayerEntity player, BlockPos pos, Direction face) {
        var hit = new BlockHitResult(pos.toCenterPos().offset(face, 0.5), face, pos, false);
        return player.getMainHandStack().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted();
    }

    private static void cut(ServerWorld world, BlockPos pos, PlayerEntity player) {
        var state = world.getBlockState(pos);
        state.getBlock().onBreak(world, pos, state, player);
        world.removeBlock(pos, false);
    }

    private static void lower(PlayerEntity player, BlockPos top, int count) {
        var stack = player.getMainHandStack();
        check(use(player, top, Direction.NORTH) && player.isUsingItem(), "Cannot start lowering");
        for (int tick = 0; tick <= count * 5 && player.isUsingItem(); tick++) {
            stack.usageTick(player.getEntityWorld(), player, stack.getMaxUseTime(player) - tick);
        }
        player.stopUsingItem();
    }

    private static PlayerEntity attach(TestContext context, BlockPos top) {
        var player = context.createMockPlayer(GameMode.SURVIVAL);
        player.refreshPositionAndAngles(top.getX() + 0.5, top.getY() + 0.5 - player.getStandingEyeHeight(),
            top.getZ() - 2.5, 0, 0);
        player.setYaw(0);
        player.setHeadYaw(0);
        player.setPitch(0);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(ModItems.CAVE_ROPE));
        context.getWorld().setBlockState(top.up(), Blocks.STONE.getDefaultState());
        check(use(player, top.up(), Direction.DOWN), "Cannot attach to ceiling");
        return player;
    }

    @GameTest
    public void craftAndHangFromLedge(TestContext context) {
        var world = context.getWorld();
        var input = CraftingRecipeInput.create(3, 3, IntStream.range(0, 9)
            .mapToObj(i -> new ItemStack(i % 3 == 1 ? ModItems.FIBER : Items.STRING)).toList());
        var recipe = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, input, world).orElseThrow();
        var coil = recipe.value().craft(input, world.getRegistryManager());
        check(coil.isOf(ModItems.CAVE_ROPE) && coil.getCount() == 1 && coil.getDamage() == 0, "Crafting result");

        var player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setStackInHand(Hand.MAIN_HAND, coil);
        var ledge = context.getAbsolutePos(new BlockPos(2, 3, 2));
        world.setBlockState(ledge, Blocks.STONE.getDefaultState());
        var hit = new BlockHitResult(ledge.toCenterPos().add(0.45, 0.5, 0), Direction.UP, ledge, false);
        var click = new ItemUsageContext(player, Hand.MAIN_HAND, hit);
        world.setBlockState(ledge.east(), Blocks.STONE.getDefaultState());
        check(!coil.useOnBlock(click).isAccepted() && coil.getDamage() == 0, "Blocked edge charged durability");
        world.removeBlock(ledge.east(), false);
        check(coil.useOnBlock(click).isAccepted() && world.getBlockState(ledge.east()).isOf(ModBlocks.CAVE_ROPE),
            "Rope should hang over the selected edge");
        cut(world, ledge.east(), player);
        check(coil.getDamage() == 0 && !coil.contains(ModComponents.ROPE_ID), "Knot removal");
        context.complete();
    }

    @GameTest
    public void partialRope(TestContext context) {
        var world = context.getWorld();
        // Leave room for the entire rope above the test structure's barrier roof.
        var top = context.getAbsolutePos(new BlockPos(2, 40, 2));
        var player = attach(context, top);
        var coil = player.getMainHandStack();
        check(coil.getMaxDamage() == 16 && coil.getDamage() == 1, "First segment costs one durability");
        check(world.getBlockState(top).isIn(BlockTags.CLIMBABLE), "Rope must be climbable");
        world.setBlockState(top.down(8), Blocks.STONE.getDefaultState());
        lower(player, top, 11);
        check(coil.getDamage() == 8 && world.getBlockState(top.down(7)).isOf(ModBlocks.CAVE_ROPE),
            "Stop before the obstacle without charging extra durability");
        check(world.getBlockState(top.down(8)).isOf(Blocks.STONE), "Replaced obstacle");

        var other = new ItemStack(ModItems.CAVE_ROPE);
        player.setStackInHand(Hand.MAIN_HAND, other);
        player.getInventory().setStack(7, coil);
        check(!use(player, top, Direction.NORTH), "Unrelated coil attached");
        var adjacent = top.east();
        world.setBlockState(adjacent.east(), Blocks.STONE.getDefaultState());
        check(use(player, adjacent.east(), Direction.WEST), "Cannot attach to wall");
        check(!use(player, top, Direction.NORTH), "Mixed up the two ropes");
        cut(world, top.down(4), player);
        check(other.getDamage() == 1 && coil.getDamage() == 0 && !coil.contains(ModComponents.ROPE_ID),
            "Only the original coil should recover");
        for (int i = 0; i < 8; i++) check(world.isAir(top.down(i)), "Segment left behind");

        player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        world.removeBlock(adjacent.east(), false);
        check(world.isAir(adjacent), "Rope remained after support was removed");
        other.inventoryTick(world, player, null);
        check(other.getDamage() == 0 && !other.contains(ModComponents.ROPE_ID), "Missing delayed refund");
        context.complete();
    }

    @GameTest
    public void fullRope(TestContext context) {
        var world = context.getWorld();
        var top = context.getAbsolutePos(new BlockPos(2, 40, 2));
        var player = attach(context, top);
        var coil = player.getMainHandStack();
        coil.set(DataComponentTypes.CUSTOM_NAME, Text.literal("A"));
        lower(player, top, 4);
        check(coil.getDamage() == 5, "Early release");
        lower(player, top, 11);
        check(coil.isEmpty() && player.getInventory().count(ModItems.CAVE_ROPE) == 0, "Coil not consumed");
        check(world.getBlockState(top.down(15)).isOf(ModBlocks.CAVE_ROPE) && world.isAir(top.down(16)), "Length");
        cut(world, top.down(15), player);
        for (int i = 0; i < 16; i++) check(world.isAir(top.down(i)), "Segment left behind");
        check(player.getInventory().count(ModItems.CAVE_ROPE) == 1, "Expected exactly one refund");
        var returned = player.getMainHandStack();
        check(returned.getName().getString().equals("A") && returned.getDamage() == 0
            && !returned.contains(ModComponents.ROPE_ID), "The returned coil must keep its name and be reusable");
        context.complete();
    }
}
