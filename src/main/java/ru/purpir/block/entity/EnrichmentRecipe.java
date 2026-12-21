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
            Items.GLOWSTONE_DUST, Items.SUGAR, Items.REDSTONE), ModItems.ENRICHED_EGG_SHELL),
        spawnEgg(ModItems.ZOMBIE_ELEMENT, ModItems.ZOMBIE_PARTICLE, Items.ZOMBIE_SPAWN_EGG),
        spawnEgg(ModItems.SKELETON_ELEMENT, ModItems.SKELETON_PARTICLE, Items.SKELETON_SPAWN_EGG)
    );

    private static EnrichmentRecipe spawnEgg(Item element, Item particle, Item egg) {
        return new EnrichmentRecipe(List.of(ModItems.ENRICHED_EGG_SHELL, element, particle, particle, particle), egg);
    }

    @Nullable
    public static EnrichmentRecipe find(Inventory inventory) {
        if (inventory.getStack(0).isEmpty()) return null;
        for (var recipe : ALL) {
            if (recipe.matches(inventory)) return recipe;
        }
        return null;
    }

    /** Cycle whole recipes until the first distinguishing ingredient is placed. */
    @Nullable
    public static EnrichmentRecipe preview(Inventory inventory, long cycle) {
        var center = inventory.getStack(0);
        if (center.isEmpty()) return null;
        var choices = ALL.stream().filter(recipe -> recipe.fits(inventory, 0, center)).toList();
        return choices.isEmpty() ? null : choices.get(Math.floorMod(cycle, choices.size()));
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
