package ru.purpir.client.datagen;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricBlockLootTableProvider;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.condition.RandomChanceLootCondition;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.registry.RegistryWrapper;
import ru.purpir.block.ModBlocks;
import ru.purpir.item.ModItems;

import java.util.concurrent.CompletableFuture;

public class ModLootTableProvider extends FabricBlockLootTableProvider {
    public ModLootTableProvider(FabricDataOutput dataOutput, CompletableFuture<RegistryWrapper.WrapperLookup> registryLookup) {
        super(dataOutput, registryLookup);
    }

    @Override
    public void generate() {
        // Bronze ore drops raw bronze
        addDrop(ModBlocks.BRONZE_ORE, oreDrops(ModBlocks.BRONZE_ORE, ModItems.RAW_BRONZE));
        addDrop(ModBlocks.BRONZE_BLOCK);

        // Titanium ore drops raw titanium
        addDrop(ModBlocks.TITANIUM_ORE, oreDrops(ModBlocks.TITANIUM_ORE, ModItems.RAW_TITANIUM));
        addDrop(ModBlocks.DEEPSLATE_TITANIUM_ORE, oreDrops(ModBlocks.DEEPSLATE_TITANIUM_ORE, ModItems.RAW_TITANIUM));
        addDrop(ModBlocks.TITANIUM_BLOCK);

        addDrop(ModBlocks.COBALT_ORE, oreDrops(ModBlocks.COBALT_ORE, ModItems.RAW_COBALT));
        addDrop(ModBlocks.DEEPSLATE_COBALT_ORE, oreDrops(ModBlocks.DEEPSLATE_COBALT_ORE, ModItems.RAW_COBALT));
        addDrop(ModBlocks.COBALT_BLOCK);
        addDrop(ModBlocks.ZINC_ORE, oreDrops(ModBlocks.ZINC_ORE, ModItems.RAW_ZINC));
        addDrop(ModBlocks.DEEPSLATE_ZINC_ORE, oreDrops(ModBlocks.DEEPSLATE_ZINC_ORE, ModItems.RAW_ZINC));
        addDrop(ModBlocks.ZINC_BLOCK);

        addDrop(ModBlocks.NETHERITE_TITANIUM_BLOCK);

        // Vacuumite ore drops raw vacuumite
        addDrop(ModBlocks.VACUUMITE_ORE, oreDrops(ModBlocks.VACUUMITE_ORE, ModItems.RAW_VACUUMITE));
        addDrop(ModBlocks.VACUUMITE_BLOCK);
        for (var metal : ModBlocks.METALS) {
            addDrop(metal.grate());
            addDrop(metal.stairs());
            addDrop(metal.slab(), slabDrops(metal.slab()));
            addDrop(metal.bars());
            addDrop(metal.door(), doorDrops(metal.door()));
            addDrop(metal.trapdoor());
        }
        addDrop(ModBlocks.DEEP_GRANITE);
        addDrop(ModBlocks.ASHEN_LIMESTONE);
        addDrop(ModBlocks.IRON_CASING);
        addDrop(ModBlocks.COBALT_CASING);
        addDrop(ModBlocks.CRUSHER);
        addDrop(ModBlocks.ENRICHMENT_TABLE);
        addDrop(ModBlocks.CONVEYOR);
        addDrop(ModBlocks.ENGINEERING_BENCH);
        addDrop(ModBlocks.CRYSTAL_GROWTH);
        addDrop(ModBlocks.SOLAR_IRIS);
        addDrop(ModBlocks.VOID_EYE_PLANT);
        addDrop(ModBlocks.VOID_LANTERN);
        addDrop(ModBlocks.LOCKED_MINER_CRATE, LootTable.builder());
        addDrop(ModBlocks.LASER_TRANSMITTER);
        
        // Weed loot tables are defined manually in resources/data/caveborn/loot_table/blocks/
    }
}
