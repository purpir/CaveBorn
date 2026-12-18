package ru.purpir.block;

import net.minecraft.block.*;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.intprovider.UniformIntProvider;
import ru.purpir.Caveborn;

import java.util.function.Function;

public class ModBlocks {
    public static final Block COOKING_POT = registerBlock("cooking_pot", CookingPotBlock::new,
        AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(2.0f, 6.0f)
            .nonOpaque().sounds(BlockSoundGroup.METAL).pistonBehavior(PistonBehavior.BLOCK));

    // Bronze Ore - spawns in End
    public static final Block BRONZE_ORE = registerBlock("bronze_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(3, 7), settings),
        AbstractBlock.Settings.create()
            .strength(3.0f, 3.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));
    
    public static final Block BRONZE_BLOCK = registerBlock("bronze_block",
        Block::new,
        AbstractBlock.Settings.create()
            .strength(5.0f, 6.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    // Titanium Ore - spawns in Overworld, very rare, needs netherite pickaxe
    public static final Block TITANIUM_ORE = registerBlock("titanium_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(5, 10), settings),
        AbstractBlock.Settings.create()
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));
    
    public static final Block DEEPSLATE_TITANIUM_ORE = registerBlock("deepslate_titanium_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(5, 10), settings),
        AbstractBlock.Settings.create()
            .strength(55.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.DEEPSLATE));
    
    public static final Block TITANIUM_BLOCK = registerBlock("titanium_block",
        Block::new,
        AbstractBlock.Settings.create()
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    // Cobalt - deep technical material, found mostly in deepslate
    public static final Block COBALT_ORE = registerBlock("cobalt_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(2, 5), settings),
        AbstractBlock.Settings.create()
            .strength(3.5f, 4.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));

    public static final Block DEEPSLATE_COBALT_ORE = registerBlock("deepslate_cobalt_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(2, 5), settings),
        AbstractBlock.Settings.create()
            .strength(4.5f, 4.5f)
            .requiresTool()
            .sounds(BlockSoundGroup.DEEPSLATE));

    public static final Block COBALT_BLOCK = registerBlock("cobalt_block",
        Block::new,
        AbstractBlock.Settings.create()
            .strength(5.0f, 6.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    // Zinc - common technical material for basic machinery
    public static final Block ZINC_ORE = registerBlock("zinc_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(1, 3), settings),
        AbstractBlock.Settings.create()
            .strength(3.0f, 3.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));

    public static final Block DEEPSLATE_ZINC_ORE = registerBlock("deepslate_zinc_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(1, 3), settings),
        AbstractBlock.Settings.create()
            .strength(4.5f, 3.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.DEEPSLATE));

    public static final Block ZINC_BLOCK = registerBlock("zinc_block",
        Block::new,
        AbstractBlock.Settings.create()
            .strength(4.5f, 6.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    // Netherite Titanium Block
    public static final Block NETHERITE_TITANIUM_BLOCK = registerBlock("netherite_titanium_block",
        Block::new,
        AbstractBlock.Settings.create()
            .strength(100.0f, 2400.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.NETHERITE));

    // Vacuumite - rare End material, easy to mine (stone pickaxe)
    public static final Block VACUUMITE_ORE = registerBlock("vacuumite_ore",
        settings -> new ExperienceDroppingBlock(UniformIntProvider.create(4, 9), settings),
        AbstractBlock.Settings.create()
            .strength(1.5f, 1.5f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));
    
    public static final Block VACUUMITE_BLOCK = registerBlock("vacuumite_block",
        Block::new,
        AbstractBlock.Settings.create()
            .strength(2.0f, 2.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    // Natural stone variants
    public static final Block DEEP_GRANITE = registerBlock("deep_granite",
        Block::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.DARK_RED)
            .strength(1.5f, 6.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));

    public static final Block ASHEN_LIMESTONE = registerBlock("ashen_limestone",
        Block::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.LIGHT_GRAY)
            .strength(1.25f, 4.2f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));

    public static final Block IRON_CASING = registerBlock("iron_casing",
        Block::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.IRON_GRAY)
            .strength(5.0f, 6.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block COBALT_CASING = registerBlock("cobalt_casing",
        Block::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.LIGHT_BLUE)
            .strength(5.5f, 6.5f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block REINFORCED_OBSIDIAN = registerBlock("reinforced_obsidian",
        Block::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.BLACK)
            .strength(200.0f, 4800.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));

    public static final Block AUTOMATIC_PLAYBACK_BLOCK = registerBlock("automatic_playback_block",
        Block::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.DARK_RED)
            .strength(8.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block CRUSHER = registerBlock("crusher",
        CrusherBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.DEEPSLATE_GRAY)
            .strength(5.0f, 8.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block AUTOMATIC_SPAWNER = registerBlock("automatic_spawner",
        AutomaticSpawnerBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.DEEPSLATE_GRAY)
            .strength(5.0f, 1200.0f)
            .requiresTool()
            .nonOpaque()
            .sounds(BlockSoundGroup.METAL));

    public static final Block LASER_TRANSMITTER = registerBlock("laser_transmitter",
        LaserTransmitterBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.DARK_RED)
            .strength(5.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block CRYSTAL_GROWTH = registerBlock("crystal_growth",
        CrystalGrowthBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.PURPLE)
            .noCollision()
            .strength(1.5f, 1.5f)
            .requiresTool()
            .nonOpaque()
            .luminance(state -> 5)
            .sounds(BlockSoundGroup.AMETHYST_CLUSTER)
            .pistonBehavior(PistonBehavior.DESTROY));

    // Weed blocks
    public static final Block WEED = registerBlockNoItem("weed",
        WeedBlock::new,
        AbstractBlock.Settings.create()
            .noCollision()
            .breakInstantly()
            .sounds(BlockSoundGroup.GRASS)
            .ticksRandomly());
    
    public static final Block WEED_TOP = registerBlockNoItem("weed_top",
        WeedTopBlock::new,
        AbstractBlock.Settings.create()
            .noCollision()
            .breakInstantly()
            .sounds(BlockSoundGroup.GRASS));

    // Hogweed (Борщевик) - высокое растение 2-8 блоков, НЕ растёт
    public static final Block HOGWEED = registerBlockNoItem("hogweed",
        HogweedBlock::new,
        AbstractBlock.Settings.create()
            .noCollision()
            .breakInstantly()
            .sounds(BlockSoundGroup.GRASS));

    public static final Block HOGWEED_PASTE = registerBlock("hogweed_paste",
        HogweedPasteBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.GREEN)
            .noCollision()
            .breakInstantly()
            .nonOpaque()
            .replaceable()
            .sounds(BlockSoundGroup.SLIME)
            .pistonBehavior(PistonBehavior.DESTROY));

    public static final Block SOLAR_IRIS = registerBlock("solar_iris",
        settings -> new FlowerBlock(StatusEffects.GLOWING, 6.0F, settings),
        AbstractBlock.Settings.create()
            .mapColor(MapColor.LIGHT_BLUE)
            .noCollision()
            .breakInstantly()
            .sounds(BlockSoundGroup.GRASS)
            .luminance(state -> 7)
            .pistonBehavior(PistonBehavior.DESTROY)
            .offset(AbstractBlock.OffsetType.XZ));

    public static final Block VOID_EYE_PLANT = registerBlock("void_eye_plant",
        settings -> new VoidEyePlantBlock(StatusEffects.BLINDNESS, 4.0F, settings),
        AbstractBlock.Settings.create()
            .mapColor(MapColor.PURPLE)
            .noCollision()
            .nonOpaque()
            .breakInstantly()
            .sounds(BlockSoundGroup.GRASS)
            .luminance(state -> 3)
            .pistonBehavior(PistonBehavior.DESTROY)
            .offset(AbstractBlock.OffsetType.XZ));

    public static final Block VOID_LANTERN = registerBlock("void_lantern",
        LanternBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.PURPLE)
            .strength(3.5f)
            .sounds(BlockSoundGroup.LANTERN)
            .luminance(state -> 12)
            .nonOpaque()
            .pistonBehavior(PistonBehavior.DESTROY));

    public static final Block LOCKED_MINER_CRATE = registerBlock("locked_miner_crate",
        LockedMinerCrateBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.BROWN)
            .strength(3.0f, 6.0f)
            .sounds(BlockSoundGroup.WOOD));

    public static final Block CHAOS_CORE = registerBlock("chaos_core",
        ChaosCoreBlock::new,
        AbstractBlock.Settings.create()
            .mapColor(MapColor.PURPLE)
            .strength(80.0f, 1800.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.NETHERITE)
            .luminance(state -> 6));

    // Titanium building blocks
    public static final Block TITANIUM_GRATE = registerBlock("titanium_grate",
        GrateBlock::new,
        AbstractBlock.Settings.create()
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.COPPER_GRATE)
            .nonOpaque()
            .allowsSpawning(Blocks::never)
            .solidBlock(Blocks::never)
            .suffocates(Blocks::never)
            .blockVision(Blocks::never));

    public static final Block TITANIUM_STAIRS = registerBlock("titanium_stairs",
        settings -> new StairsBlock(TITANIUM_BLOCK.getDefaultState(), settings),
        AbstractBlock.Settings.create()
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block TITANIUM_SLAB = registerBlock("titanium_slab",
        SlabBlock::new,
        AbstractBlock.Settings.create()
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block TITANIUM_BARS = registerBlock("titanium_bars",
        PaneBlock::new,
        AbstractBlock.Settings.create()
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL)
            .nonOpaque());

    public static final BlockSetType TITANIUM_BLOCK_SET_TYPE = new BlockSetType(
        "titanium",
        false, // canOpenByHand - false для редстоун-only (как железная дверь)
        false, // canOpenByWindCharge
        false, // canButtonBeActivatedByArrows
        BlockSetType.ActivationRule.MOBS, // pressurePlateSensitivity
        BlockSoundGroup.METAL,
        SoundEvents.BLOCK_IRON_DOOR_CLOSE,
        SoundEvents.BLOCK_IRON_DOOR_OPEN,
        SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE,
        SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN,
        SoundEvents.BLOCK_METAL_PRESSURE_PLATE_CLICK_OFF,
        SoundEvents.BLOCK_METAL_PRESSURE_PLATE_CLICK_ON,
        SoundEvents.BLOCK_STONE_BUTTON_CLICK_OFF,
        SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON
    );

    public static final Block TITANIUM_DOOR = registerBlock("titanium_door",
        settings -> new DoorBlock(TITANIUM_BLOCK_SET_TYPE, settings),
        AbstractBlock.Settings.create()
            .mapColor(MapColor.LIGHT_GRAY)
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .nonOpaque()
            .pistonBehavior(PistonBehavior.DESTROY));

    public static final Block TITANIUM_TRAPDOOR = registerBlock("titanium_trapdoor",
        settings -> new TrapdoorBlock(TITANIUM_BLOCK_SET_TYPE, settings),
        AbstractBlock.Settings.create()
            .mapColor(MapColor.LIGHT_GRAY)
            .strength(50.0f, 1200.0f)
            .requiresTool()
            .nonOpaque()
            .allowsSpawning(Blocks::never));

    // Example multiblock block (for testing)
    public static final Block EXAMPLE_MULTIBLOCK = registerBlock("example_multiblock",
        ru.purpir.multiblock.example.ExampleMultiblockBlock::new,
        AbstractBlock.Settings.create()
            .strength(5.0f, 6.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.METAL));

    public static final Block EVENT_ALTAR_BUILDER = registerBlock("event_altar_builder",
        EventAltarBuilderBlock::new,
        AbstractBlock.Settings.create()
            .noCollision()
            .breakInstantly()
            .nonOpaque()
            .sounds(BlockSoundGroup.STONE));
    
    // Test colored block (for testing dynamic textures)
    public static final Block TEST_COLORED_BLOCK = registerBlock("test_colored_block",
        TestColoredBlock::new,
        AbstractBlock.Settings.create()
            .strength(3.0f, 3.0f)
            .requiresTool()
            .sounds(BlockSoundGroup.STONE));

    private static Block registerBlock(String name, Function<AbstractBlock.Settings, Block> factory, 
                                        AbstractBlock.Settings settings) {
        RegistryKey<Block> blockKey = RegistryKey.of(RegistryKeys.BLOCK, Identifier.of(Caveborn.MOD_ID, name));
        Block block = Registry.register(Registries.BLOCK, blockKey, factory.apply(settings.registryKey(blockKey)));
        registerBlockItem(name, block);
        return block;
    }

    private static Block registerBlockNoItem(String name, Function<AbstractBlock.Settings, Block> factory, 
                                              AbstractBlock.Settings settings) {
        RegistryKey<Block> blockKey = RegistryKey.of(RegistryKeys.BLOCK, Identifier.of(Caveborn.MOD_ID, name));
        return Registry.register(Registries.BLOCK, blockKey, factory.apply(settings.registryKey(blockKey)));
    }

    private static void registerBlockItem(String name, Block block) {
        RegistryKey<Item> itemKey = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(Caveborn.MOD_ID, name));
        Registry.register(Registries.ITEM, itemKey, new BlockItem(block, new Item.Settings().registryKey(itemKey).useBlockPrefixedTranslationKey()));
    }

    public static void registerModBlocks() {
        Caveborn.LOGGER.info("Registering Mod Blocks for " + Caveborn.MOD_ID);
    }
}
