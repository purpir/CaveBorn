package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.entity.EnrichmentRecipe;
import ru.purpir.block.entity.EnrichmentTableBlockEntity;
import ru.purpir.item.ModItems;

import java.util.List;

public class EnrichmentTableTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    @GameTest
    public void differentRecipeInputs(TestContext context) {
        // A separate fixture exercises another base and reagents without adding a survival recipe.
        var other = new EnrichmentRecipe(List.of(Items.IRON_INGOT, Items.AMETHYST_SHARD,
            Items.LAPIS_LAZULI, Items.SUGAR, Items.REDSTONE), Items.GOLD_INGOT);
        var inventory = new SimpleInventory(EnrichmentRecipe.SIZE);
        inventory.setStack(2, new ItemStack(Items.LAPIS_LAZULI));
        check(other.fits(inventory, 0, new ItemStack(Items.IRON_INGOT)), "Reagent before base");
        check(!EnrichmentRecipe.accepts(inventory, 0, new ItemStack(ModItems.EGG_SHELL)), "Mixed recipes");
        for (int i = 0; i < inventory.size(); i++) inventory.setStack(i, new ItemStack(other.inputs().get(i)));
        check(other.matches(inventory), "Second recipe should match its own inputs");
        check(!other.fits(inventory, 2, new ItemStack(Items.GLOWSTONE_DUST)), "Wrong reagent for second recipe");
        context.complete();
    }

    @GameTest
    public void enrichShell(TestContext context) {
        var world = context.getWorld();
        var input = CraftingRecipeInput.create(3, 3, List.of(
            Items.GOLD_INGOT, ModItems.ENRICHED_CRYSTAL_DUST, Items.GOLD_INGOT,
            Items.AIR, Items.CRAFTING_TABLE, Items.AIR,
            Items.OBSIDIAN, Items.OBSIDIAN, Items.OBSIDIAN
        ).stream().map(ItemStack::new).toList());
        var recipe = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, input, world).orElseThrow();
        check(recipe.value().craft(input, world.getRegistryManager()).isOf(ModBlocks.ENRICHMENT_TABLE.asItem()), "Table recipe");

        var pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        var state = ModBlocks.ENRICHMENT_TABLE.getDefaultState();
        world.setBlockState(pos, state);
        var table = (EnrichmentTableBlockEntity) world.getBlockEntity(pos);
        check(EnrichmentRecipe.forInput(table.getStack(0)) == null, "Empty table selected a recipe");
        check(EnrichmentRecipe.forInput(new ItemStack(Items.STONE)) == null, "Unknown item selected a recipe");
        check(!table.isValid(2, new ItemStack(Items.GLOWSTONE)), "Glowstone blocks must be rejected");
        var ingredients = List.of(ModItems.EGG_SHELL, ModItems.ENRICHED_CRYSTAL_DUST, Items.GLOWSTONE_DUST, Items.SUGAR, Items.REDSTONE);
        for (int i = 0; i < ingredients.size(); i++) {
            var stack = new ItemStack(ingredients.get(i));
            check(table.isValid(i, stack) && table.getMaxCount(stack) == 1, "Slot " + i);
            table.setStack(i, stack);
        }
        check(EnrichmentRecipe.forInput(table.getStack(0)).inputs().equals(ingredients), "Wrong ingredient hints");
        for (int i = 0; i < 50; i++) EnrichmentTableBlockEntity.tick(world, pos, state, table);
        check(table.displayStack().isOf(ModItems.EGG_SHELL), "Active table must show the input");
        var sugar = table.removeStack(3, 1);
        EnrichmentTableBlockEntity.tick(world, pos, state, table);
        check(table.displayStack().isEmpty(), "Interrupted table must stop rendering");
        table.setStack(3, sugar);
        for (int i = 0; i < 900; i++) EnrichmentTableBlockEntity.tick(world, pos, state, table);

        var data = table.createNbtWithIdentifyingData(world.getRegistryManager());
        var restored = (EnrichmentTableBlockEntity) BlockEntity.createFromNbt(pos, state, data, world.getRegistryManager());
        check(restored.displayStack().isOf(ModItems.EGG_SHELL), "Reloaded table must resume rendering");
        for (int i = 0; i < 899; i++) EnrichmentTableBlockEntity.tick(world, pos, state, restored);
        for (int i = 0; i < ingredients.size(); i++) {
            check(restored.getStack(i).isOf(ingredients.get(i)), "Ingredient consumed early in slot " + i);
        }
        EnrichmentTableBlockEntity.tick(world, pos, state, restored);
        var shell = restored.getStack(0);
        check(restored.displayStack().isEmpty(), "Finished table must stop rendering");
        check(shell.isOf(ModItems.ENRICHED_EGG_SHELL) && !shell.hasGlint() && shell.getCount() == 1, "Animated shell without enchantment glint");
        check(EnrichmentRecipe.forInput(shell) == null, "Finished table still shows ingredient hints");
        for (int i = 1; i < ingredients.size(); i++) check(restored.getStack(i).isEmpty(), "Unused ingredient " + i);
        context.complete();
    }
}
