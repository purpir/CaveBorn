package ru.purpir.world;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.LootTables;
import net.minecraft.loot.condition.KilledByPlayerLootCondition;
import net.minecraft.loot.condition.RandomChanceWithEnchantedBonusLootCondition;
import net.minecraft.loot.entry.EmptyEntry;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import ru.purpir.item.ModItems;

public final class ElementLoot {
    private ElementLoot() {}

    public static void register() {
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            if (key == EntityType.ZOMBIE.getLootTableKey().orElseThrow()) {
                addParticle(table, ModItems.ZOMBIE_PARTICLE, registries);
            } else if (key == EntityType.SKELETON.getLootTableKey().orElseThrow()) {
                addParticle(table, ModItems.SKELETON_PARTICLE, registries);
            } else if (key == MinersCampFeature.BARREL_LOOT_TABLE) add(table, 60, 2);
            else if (key == LootTables.PILLAGER_OUTPOST_CHEST) add(table, 100, 4);
            else if (trialChamber(key)) add(table, 160, 10);
            else if (key == LootTables.ANCIENT_CITY_CHEST || key == LootTables.ANCIENT_CITY_ICE_BOX_CHEST)
                add(table, 240, 20);
            else if (key == LootTables.END_CITY_TREASURE_CHEST) add(table, 300, 40);
        });
    }

    private static void addParticle(LootTable.Builder table, Item particle, RegistryWrapper.WrapperLookup registries) {
        table.pool(LootPool.builder().rolls(ConstantLootNumberProvider.create(1))
            .conditionally(KilledByPlayerLootCondition.builder())
            .conditionally(RandomChanceWithEnchantedBonusLootCondition.builder(registries, 0.01f, 0.01f))
            .with(ItemEntry.builder(particle)));
    }

    // Include each vault once, never its nested common, rare or unique tables.
    private static boolean trialChamber(RegistryKey<LootTable> key) {
        return key == LootTables.TRIAL_CHAMBERS_REWARD_CHEST
            || key == LootTables.TRIAL_CHAMBERS_REWARD_OMINOUS_CHEST
            || key == LootTables.TRIAL_CHAMBERS_SUPPLY_CHEST
            || key == LootTables.TRIAL_CHAMBERS_CORRIDOR_CHEST
            || key == LootTables.TRIAL_CHAMBERS_INTERSECTION_CHEST
            || key == LootTables.TRIAL_CHAMBERS_INTERSECTION_BARREL_CHEST
            || key == LootTables.TRIAL_CHAMBERS_ENTRANCE_CHEST;
    }

    // Weights out of 10,000. The four craftable elements share one chance equally.
    private static void add(LootTable.Builder table, int ordinary, int moon) {
        table.pool(LootPool.builder().rolls(ConstantLootNumberProvider.create(1))
            .with(EmptyEntry.builder().weight(10_000 - ordinary - moon))
            .with(ItemEntry.builder(ModItems.FIRE_ELEMENT).weight(ordinary / 4))
            .with(ItemEntry.builder(ModItems.WATER_ELEMENT).weight(ordinary / 4))
            .with(ItemEntry.builder(ModItems.ICE_ELEMENT).weight(ordinary / 4))
            .with(ItemEntry.builder(ModItems.GRASS_ELEMENT).weight(ordinary / 4))
            .with(ItemEntry.builder(ModItems.MOON_ELEMENT).weight(moon)));
    }
}
