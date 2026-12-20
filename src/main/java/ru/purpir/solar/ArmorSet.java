package ru.purpir.solar;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import ru.purpir.component.ModComponents;
import ru.purpir.item.ModItems;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public enum ArmorSet {
    LEATHER(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS),
    COPPER(Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS),
    CHAINMAIL(Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS),
    IRON(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS),
    GOLDEN(Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS),
    DIAMOND(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS),
    NETHERITE(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS),
    BRONZE(ModItems.BRONZE_HELMET, ModItems.BRONZE_CHESTPLATE, ModItems.BRONZE_LEGGINGS, ModItems.BRONZE_BOOTS),
    NETHERITE_TITANIUM(ModItems.NETHERITE_TITANIUM_HELMET, ModItems.NETHERITE_TITANIUM_CHESTPLATE,
        ModItems.NETHERITE_TITANIUM_LEGGINGS, ModItems.NETHERITE_TITANIUM_BOOTS);

    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final Map<Item, ArmorSet> BY_ITEM = new IdentityHashMap<>();
    static {
        for (var set : values()) for (var item : set.pieces) BY_ITEM.put(item, set);
    }

    public final List<Item> pieces;
    public final String key = "armor.caveborn." + name().toLowerCase(Locale.ROOT);

    ArmorSet(Item... pieces) {
        this.pieces = List.of(pieces);
    }

    public static ArmorSet of(ItemStack stack) {
        return BY_ITEM.get(stack.getItem());
    }

    public boolean worn(PlayerEntity player, int index) {
        if (player == null || player.isSpectator()) return false;
        var stack = player.getEquippedStack(SLOTS.get(index));
        return stack.isOf(pieces.get(index)) && stack.getOrDefault(ModComponents.SOLAR_INFUSED, false);
    }

    public int count(PlayerEntity player) {
        int count = 0;
        for (int i = 0; i < 4; i++) if (worn(player, i)) count++;
        return count;
    }

    public boolean full(PlayerEntity player) {
        return count(player) == 4;
    }
}
