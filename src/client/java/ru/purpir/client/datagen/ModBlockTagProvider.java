package ru.purpir.client.datagen;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagProvider;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.BlockTags;
import ru.purpir.block.ModBlocks;

import java.util.concurrent.CompletableFuture;

public class ModBlockTagProvider extends FabricTagProvider.BlockTagProvider {
    public ModBlockTagProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registriesFuture) {
        super(output, registriesFuture);
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup wrapperLookup) {
        valueLookupBuilder(BlockTags.PICKAXE_MINEABLE)
            .add(ModBlocks.BRONZE_ORE)
            .add(ModBlocks.BRONZE.all())
            .add(ModBlocks.TITANIUM_ORE)
            .add(ModBlocks.DEEPSLATE_TITANIUM_ORE)
            .add(ModBlocks.TITANIUM.all())
            .add(ModBlocks.COBALT_ORE)
            .add(ModBlocks.DEEPSLATE_COBALT_ORE)
            .add(ModBlocks.COBALT.all())
            .add(ModBlocks.ZINC_ORE)
            .add(ModBlocks.DEEPSLATE_ZINC_ORE)
            .add(ModBlocks.ZINC.all())
            .add(ModBlocks.NETHERITE_TITANIUM.all())
            .add(ModBlocks.VACUUMITE_ORE)
            .add(ModBlocks.VACUUMITE.all())
            .add(ModBlocks.DEEP_GRANITE)
            .add(ModBlocks.ASHEN_LIMESTONE)
            .add(ModBlocks.IRON_CASING)
            .add(ModBlocks.COBALT_CASING)
            .add(ModBlocks.CRUSHER)
            .add(ModBlocks.ENRICHMENT_TABLE)
            .add(ModBlocks.CONVEYOR)
            .add(ModBlocks.ENGINEERING_BENCH)
            .add(ModBlocks.COOKING_POT)
            .add(ModBlocks.CRYSTAL_GROWTH)
            .add(ModBlocks.CHAOS_CORE);

        valueLookupBuilder(BlockTags.INCORRECT_FOR_WOODEN_TOOL)
            .add(ModBlocks.BRONZE_ORE)
            .add(ModBlocks.BRONZE.all())
            .add(ModBlocks.IRON_CASING)
            .add(ModBlocks.COBALT_CASING)
            .add(ModBlocks.CRYSTAL_GROWTH)
            .add(ModBlocks.CHAOS_CORE)
            .add(ModBlocks.TITANIUM_ORE)
            .add(ModBlocks.DEEPSLATE_TITANIUM_ORE)
            .add(ModBlocks.TITANIUM.all())
            .add(ModBlocks.COBALT_ORE)
            .add(ModBlocks.DEEPSLATE_COBALT_ORE)
            .add(ModBlocks.COBALT.all())
            .add(ModBlocks.ZINC_ORE)
            .add(ModBlocks.DEEPSLATE_ZINC_ORE)
            .add(ModBlocks.ZINC.all())
            .add(ModBlocks.NETHERITE_TITANIUM.all());

        for (var tier : java.util.List.of(BlockTags.INCORRECT_FOR_STONE_TOOL, BlockTags.INCORRECT_FOR_COPPER_TOOL)) {
            valueLookupBuilder(tier)
                .add(ModBlocks.BRONZE_ORE)
                .add(ModBlocks.BRONZE.all())
                .add(ModBlocks.TITANIUM_ORE)
                .add(ModBlocks.DEEPSLATE_TITANIUM_ORE)
                .add(ModBlocks.TITANIUM.all())
                .add(ModBlocks.COBALT_ORE)
                .add(ModBlocks.DEEPSLATE_COBALT_ORE)
                .add(ModBlocks.COBALT.all())
                .add(ModBlocks.COBALT_CASING)
                .add(ModBlocks.NETHERITE_TITANIUM.all());
        }

        valueLookupBuilder(BlockTags.INCORRECT_FOR_GOLD_TOOL)
            .add(ModBlocks.BRONZE_ORE)
            .add(ModBlocks.BRONZE.all())
            .add(ModBlocks.TITANIUM_ORE)
            .add(ModBlocks.DEEPSLATE_TITANIUM_ORE)
            .add(ModBlocks.TITANIUM.all())
            .add(ModBlocks.COBALT_ORE)
            .add(ModBlocks.DEEPSLATE_COBALT_ORE)
            .add(ModBlocks.COBALT.all())
            .add(ModBlocks.COBALT_CASING)
            .add(ModBlocks.NETHERITE_TITANIUM.all());

        valueLookupBuilder(BlockTags.INCORRECT_FOR_IRON_TOOL)
            .add(ModBlocks.TITANIUM_ORE)
            .add(ModBlocks.DEEPSLATE_TITANIUM_ORE)
            .add(ModBlocks.TITANIUM.all())
            .add(ModBlocks.NETHERITE_TITANIUM.all());

        valueLookupBuilder(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)
            .add(ModBlocks.TITANIUM_ORE)
            .add(ModBlocks.DEEPSLATE_TITANIUM_ORE)
            .add(ModBlocks.TITANIUM.all())
            .add(ModBlocks.NETHERITE_TITANIUM.all());

        for (var metal : ModBlocks.METALS) {
            valueLookupBuilder(BlockTags.DOORS).add(metal.door());
            valueLookupBuilder(BlockTags.TRAPDOORS).add(metal.trapdoor());
            valueLookupBuilder(BlockTags.SLABS).add(metal.slab());
            valueLookupBuilder(BlockTags.STAIRS).add(metal.stairs());
        }
    }
}
