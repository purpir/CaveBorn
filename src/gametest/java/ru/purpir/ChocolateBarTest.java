package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.world.GameMode;
import ru.purpir.item.ModItems;

import java.util.stream.IntStream;

public class ChocolateBarTest {
    @GameTest
    public void craftAndEat(TestContext context) {
        var world = context.getWorld();
        var input = CraftingRecipeInput.create(3, 3, IntStream.range(0, 9)
            .mapToObj(i -> i % 4 == 0 ? ItemStack.EMPTY : new ItemStack(Items.COCOA_BEANS)).toList());
        var recipe = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, input, world).orElseThrow();
        var bar = recipe.value().craft(input, world.getRegistryManager());
        if (!bar.isOf(ModItems.CHOCOLATE_BAR) || bar.getCount() != 1) {
            throw new IllegalStateException("Six cocoa beans should craft one chocolate bar");
        }

        var player = context.createMockPlayer(GameMode.SURVIVAL);
        player.getHungerManager().setFoodLevel(10);
        player.setStackInHand(Hand.MAIN_HAND, bar);
        if (!bar.use(world, player, Hand.MAIN_HAND).isAccepted() || !player.isUsingItem()) {
            throw new IllegalStateException("Hungry player cannot start eating the chocolate bar");
        }
        if (!bar.finishUsing(world, player).isEmpty() || player.getHungerManager().getFoodLevel() != 15) {
            throw new IllegalStateException("Eating one chocolate bar should restore five hunger points");
        }
        context.complete();
    }
}
