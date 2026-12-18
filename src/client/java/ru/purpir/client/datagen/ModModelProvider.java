package ru.purpir.client.datagen;

import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.minecraft.client.data.BlockStateModelGenerator;
import net.minecraft.client.data.ItemModelGenerator;
import net.minecraft.client.data.Models;
import ru.purpir.block.ModBlocks;
import ru.purpir.item.ModItems;

public class ModModelProvider extends FabricModelProvider {
    public ModModelProvider(FabricDataOutput output) {
        super(output);
    }

    @Override
    public void generateBlockStateModels(BlockStateModelGenerator blockStateModelGenerator) {
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.BRONZE_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.BRONZE_BLOCK);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.TITANIUM_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.DEEPSLATE_TITANIUM_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.COBALT_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.DEEPSLATE_COBALT_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.COBALT_BLOCK);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.ZINC_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.DEEPSLATE_ZINC_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.ZINC_BLOCK);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.NETHERITE_TITANIUM_BLOCK);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.VACUUMITE_ORE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.VACUUMITE_BLOCK);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.DEEP_GRANITE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.ASHEN_LIMESTONE);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.IRON_CASING);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.COBALT_CASING);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.REINFORCED_OBSIDIAN);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.AUTOMATIC_PLAYBACK_BLOCK);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.CHAOS_CORE);
        
        // Titanium building blocks - используем pool для titanium_block чтобы избежать дубликата
        BlockStateModelGenerator.BlockTexturePool titaniumPool = blockStateModelGenerator.registerCubeAllModelTexturePool(ModBlocks.TITANIUM_BLOCK);
        blockStateModelGenerator.registerSimpleCubeAll(ModBlocks.TITANIUM_GRATE);
        titaniumPool.stairs(ModBlocks.TITANIUM_STAIRS);
        titaniumPool.slab(ModBlocks.TITANIUM_SLAB);
        
        // Titanium bars - модели создаются вручную (см. resources/assets/caveborn/)
        blockStateModelGenerator.registerDoor(ModBlocks.TITANIUM_DOOR);
        blockStateModelGenerator.registerTrapdoor(ModBlocks.TITANIUM_TRAPDOOR);

    }

    @Override
    public void generateItemModels(ItemModelGenerator itemModelGenerator) {
        // Misc
        itemModelGenerator.register(ModItems.FIBER, Models.GENERATED);
        itemModelGenerator.register(ModItems.BAG, Models.GENERATED);
        itemModelGenerator.register(ModItems.CRACK_HAMMER, Models.HANDHELD);
        itemModelGenerator.register(ModItems.SOLAR_CRYSTAL, Models.GENERATED);
        itemModelGenerator.register(ModItems.SOLAR_INFUSION_GUIDE, Models.GENERATED);
        itemModelGenerator.register(ModItems.BESTIARY, Models.GENERATED);
        
        itemModelGenerator.register(ModItems.BRONZE_INGOT, Models.GENERATED);
        itemModelGenerator.register(ModItems.RAW_BRONZE, Models.GENERATED);
        itemModelGenerator.register(ModItems.BRONZE_SWORD, Models.HANDHELD);
        itemModelGenerator.register(ModItems.BRONZE_PICKAXE, Models.HANDHELD);
        itemModelGenerator.register(ModItems.BRONZE_AXE, Models.HANDHELD);
        itemModelGenerator.register(ModItems.BRONZE_SHOVEL, Models.HANDHELD);
        itemModelGenerator.register(ModItems.BRONZE_HOE, Models.HANDHELD);
        itemModelGenerator.register(ModItems.BRONZE_HELMET, Models.GENERATED);
        itemModelGenerator.register(ModItems.BRONZE_CHESTPLATE, Models.GENERATED);
        itemModelGenerator.register(ModItems.BRONZE_LEGGINGS, Models.GENERATED);
        itemModelGenerator.register(ModItems.BRONZE_BOOTS, Models.GENERATED);

        itemModelGenerator.register(ModItems.TITANIUM_INGOT, Models.GENERATED);
        itemModelGenerator.register(ModItems.RAW_TITANIUM, Models.GENERATED);
        itemModelGenerator.register(ModItems.COBALT_INGOT, Models.GENERATED);
        itemModelGenerator.register(ModItems.RAW_COBALT, Models.GENERATED);
        itemModelGenerator.register(ModItems.ZINC_INGOT, Models.GENERATED);
        itemModelGenerator.register(ModItems.RAW_ZINC, Models.GENERATED);
        itemModelGenerator.register(ModItems.ZINC_KNIFE, Models.HANDHELD);

        itemModelGenerator.register(ModItems.VACUUMITE_INGOT, Models.GENERATED);
        itemModelGenerator.register(ModItems.RAW_VACUUMITE, Models.GENERATED);
        itemModelGenerator.register(ModItems.VACUUMITE_MAGNET, Models.GENERATED);
        itemModelGenerator.register(ModItems.VACUUMITE_SWORD, Models.HANDHELD);
        itemModelGenerator.register(ModItems.VACUUMITE_PICKAXE, Models.HANDHELD);
        itemModelGenerator.registerBow(ModItems.VACUUMITE_BOW);
        itemModelGenerator.register(ModItems.LIMESTONE_DUST, Models.GENERATED);
        itemModelGenerator.register(ModItems.CRYSTAL_DUST, Models.GENERATED);
        itemModelGenerator.register(ModItems.ENDER_PEARL_SHARD, Models.GENERATED);
        itemModelGenerator.register(ModItems.OBSIDIAN_PLATE, Models.GENERATED);
        itemModelGenerator.register(ModItems.GLASS_EGG_SHELL, Models.GENERATED);
        itemModelGenerator.register(ModItems.ENRICHED_CRYSTAL_DUST, Models.GENERATED);
        itemModelGenerator.register(ModItems.EGG_SHELL, Models.GENERATED);

        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_INGOT, Models.GENERATED);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_SWORD, Models.HANDHELD);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_PICKAXE, Models.HANDHELD);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_AXE, Models.HANDHELD);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_SHOVEL, Models.HANDHELD);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_HOE, Models.HANDHELD);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_HELMET, Models.GENERATED);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_CHESTPLATE, Models.GENERATED);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_LEGGINGS, Models.GENERATED);
        itemModelGenerator.register(ModItems.NETHERITE_TITANIUM_BOOTS, Models.GENERATED);
    }
}
