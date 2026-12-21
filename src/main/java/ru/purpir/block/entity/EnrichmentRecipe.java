package ru.purpir.block.entity;

import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.jetbrains.annotations.Nullable;
import ru.purpir.item.ModItems;

import java.util.List;

/** Slots start in the center, then run clockwise from the top. */
public record EnrichmentRecipe(List<Item> inputs, Item output) {
    public static final int SIZE = 5;
    public static final int TICKS = 90 * 20;
    public static final List<EnrichmentRecipe> ALL = List.of(
        new EnrichmentRecipe(List.of(ModItems.EGG_SHELL, ModItems.ENRICHED_CRYSTAL_DUST,
            Items.GLOWSTONE_DUST, Items.SUGAR, Items.REDSTONE), ModItems.ENRICHED_EGG_SHELL)
    );

    @Nullable
    public static EnrichmentRecipe forInput(ItemStack center) {
        if (center.isEmpty()) return null;
        for (var recipe : ALL) {
            if (center.isOf(recipe.inputs.get(0))) return recipe;
        }
        return null;
    }

    public boolean matches(Inventory inventory) {
        for (int i = 0; i < SIZE; i++) {
            if (!inventory.getStack(i).isOf(inputs.get(i))) return false;
        }
        return true;
    }

    public static boolean accepts(Inventory inventory, int slot, ItemStack stack) {
        // Allow loading in any order, but never mix ingredients from incompatible recipes.
        for (var recipe : ALL) {
            if (recipe.fits(inventory, slot, stack)) return true;
        }
        return false;
    }

    public boolean fits(Inventory inventory, int slot, ItemStack stack) {
        if (!stack.isOf(inputs.get(slot))) return false;
        for (int i = 0; i < SIZE; i++) {
            ItemStack other = inventory.getStack(i);
            if (i != slot && !other.isEmpty() && !other.isOf(inputs.get(i))) return false;
        }
        return true;
    }

    public static boolean isResult(ItemStack stack) {
        for (var recipe : ALL) {
            if (stack.isOf(recipe.output)) return true;
        }
        return false;
    }
}
