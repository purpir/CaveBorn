package ru.purpir.item;

import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.item.DyeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RawShapedRecipe;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.recipe.SpecialCraftingRecipe;
import net.minecraft.recipe.SpecialCraftingRecipe.SpecialRecipeSerializer;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.display.RecipeDisplay;
import net.minecraft.recipe.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.recipe.display.SlotDisplay;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.world.World;
import ru.purpir.Caveborn;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ChalkRecipe extends ShapedRecipe {
    private static final RecipeSerializer<ChalkRecipe> PAIR = new SpecialRecipeSerializer<>(ChalkRecipe::new);
    private static final RecipeSerializer<Finish> FINISH = new SpecialRecipeSerializer<>(Finish::new);

    static void register() {
        Registry.register(Registries.RECIPE_SERIALIZER, Identifier.of(Caveborn.MOD_ID, "miners_chalk"), PAIR);
        Registry.register(Registries.RECIPE_SERIALIZER, Identifier.of(Caveborn.MOD_ID, "miners_chalk_finish"), FINISH);
        RecipeSynchronization.synchronizeRecipeSerializer(PAIR);
        RecipeSynchronization.synchronizeRecipeSerializer(FINISH);
    }

    private ChalkRecipe(CraftingRecipeCategory category) {
        super("", category, RawShapedRecipe.create(Map.of('D', Ingredient.ofItems(ModItems.LIMESTONE_DUST),
            'C', Ingredient.ofItems(Items.CLAY_BALL)), "D", "C", "D"), new ItemStack(ModItems.MINERS_CHALK));
    }

    @Override public RecipeSerializer<ChalkRecipe> getSerializer() { return PAIR; }

    @Override public DefaultedList<ItemStack> getRecipeRemainders(CraftingRecipeInput input) {
        // Vanilla uses the trimmed pattern. A stacked clay ingredient sends the extra stick to inventory.
        var remainders = super.getRecipeRemainders(input);
        remainders.set(1, new ItemStack(ModItems.MINERS_CHALK));
        return remainders;
    }

    private static final class Finish extends SpecialCraftingRecipe {
        Finish(CraftingRecipeCategory category) { super(category); }

        @Override public RecipeSerializer<Finish> getSerializer() { return FINISH; }

        @Override public boolean matches(CraftingRecipeInput input, World world) {
            return !result(input).isEmpty();
        }

        @Override public ItemStack craft(CraftingRecipeInput input, RegistryWrapper.WrapperLookup registries) {
            return result(input);
        }

        private ItemStack result(CraftingRecipeInput input) {
            if (input.getStackCount() != 2) return ItemStack.EMPTY;
            ItemStack chalk = ItemStack.EMPTY;
            Item ingredient = Items.AIR;
            for (var stack : input.getStacks()) {
                if (stack.isOf(ModItems.MINERS_CHALK)) chalk = stack;
                else if (!stack.isEmpty()) ingredient = stack.getItem();
            }
            return chalk.isEmpty() ? ItemStack.EMPTY : finish(chalk, ingredient);
        }

        private ItemStack finish(ItemStack chalk, Item ingredient) {
            var output = chalk.copyWithCount(1);
            if (ingredient instanceof DyeItem dye) {
                output.set(DataComponentTypes.DYED_COLOR, new DyedColorComponent(dye.getColor().getEntityColor() & 0xFFFFFF));
            } else if (ingredient == Items.GLOW_INK_SAC && !chalk.getOrDefault(MinersChalkItem.GLOW, false)) {
                output.set(MinersChalkItem.GLOW, true);
            } else return ItemStack.EMPTY;
            return output;
        }

        @Override public List<RecipeDisplay> getDisplays() {
            List<RecipeDisplay> displays = new ArrayList<>();
            for (var color : DyeColor.values()) displays.add(display(DyeItem.byColor(color)));
            displays.add(display(Items.GLOW_INK_SAC));
            return displays;
        }

        private RecipeDisplay display(Item ingredient) {
            return new ShapelessCraftingRecipeDisplay(List.of(new SlotDisplay.ItemSlotDisplay(ingredient),
                new SlotDisplay.ItemSlotDisplay(ModItems.MINERS_CHALK)),
                new SlotDisplay.StackSlotDisplay(finish(new ItemStack(ModItems.MINERS_CHALK), ingredient)),
                new SlotDisplay.ItemSlotDisplay(Items.CRAFTING_TABLE));
        }
    }
}
