package ru.purpir.enchantment;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.component.ModComponents;

import java.util.Set;

public final class SolarAwakening {
    public static final int MAX_RANK = 3;
    public static final int LEVEL_COST = 5;
    private static final Set<Item> SUPPORTED_ITEMS = Set.of(Items.TRIDENT, Items.MACE, Items.WIND_CHARGE);
    private static final EntityAttributeModifier MACE_DAMAGE = new EntityAttributeModifier(
        Identifier.of(Caveborn.MOD_ID, "awakened_mace_damage"), 5.0, EntityAttributeModifier.Operation.ADD_VALUE);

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

        int nextRank = rank + 1;
        ItemStack result = left.copyWithCount(1);
        result.set(ModComponents.SOLAR_AWAKENING, nextRank);
        if (result.isOf(Items.MACE)) {
            result.set(DataComponentTypes.MAX_DAMAGE, switch (nextRank) {
                case 1 -> 1000;
                case 2 -> 1500;
                default -> 3000;
            });
            if (nextRank >= 2) {
                var modifiers = result.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
                result.set(DataComponentTypes.ATTRIBUTE_MODIFIERS,
                    modifiers.with(EntityAttributes.ATTACK_DAMAGE, MACE_DAMAGE, AttributeModifierSlot.MAINHAND));
            }
        }
        return result;
    }
}
