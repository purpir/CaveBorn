package ru.purpir.enchantment;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import ru.purpir.component.ModComponents;

import java.util.Set;

public final class SolarAwakening {
    public static final int MAX_RANK = 3;
    public static final int LEVEL_COST = 5;
    private static final Set<Item> SUPPORTED_ITEMS = Set.of(Items.TRIDENT);

    private SolarAwakening() {}

    public static boolean supportsItem(Item item) {
        return SUPPORTED_ITEMS.contains(item);
    }

    public static boolean supports(ItemStack stack) {
        return supportsItem(stack.getItem()) && SolarInfusionSystem.isInfused(stack);
    }

    public static int rank(ItemStack stack) {
        return supports(stack) ? stack.getOrDefault(ModComponents.SOLAR_AWAKENING, 0) : 0;
    }

    public static String numeral(int rank) {
        return "I".repeat(rank);
    }

    public static ItemStack combine(ItemStack left, ItemStack right) {
        if (!supports(left) || !supports(right) || !left.isOf(right.getItem())) {
            return ItemStack.EMPTY;
        }
        int rank = rank(left);
        if (rank != rank(right) || rank >= MAX_RANK) {
            return ItemStack.EMPTY;
        }

        ItemStack result = left.copyWithCount(1);
        result.set(ModComponents.SOLAR_AWAKENING, rank + 1);
        return result;
    }
}
