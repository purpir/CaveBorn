package ru.purpir.block;

import net.fabricmc.fabric.api.object.builder.v1.block.type.WoodTypeBuilder;
import net.fabricmc.fabric.api.registry.CompostingChanceRegistry;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.fabricmc.fabric.api.registry.StrippableBlockRegistry;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.*;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.world.ModConfiguredFeatures;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

public final class MapleBlocks {
    // Paletted sign sprites are generated in the source sprite's namespace.
    private static final WoodType MAPLE = WoodTypeBuilder.copyOf(WoodType.OAK)
        .register(Identifier.ofVanilla("oak_caveborn_maple"), BlockSetType.OAK);
    private static final SaplingGenerator TREE = new SaplingGenerator("caveborn:maple",
        Optional.empty(), Optional.of(ModConfiguredFeatures.MAPLE_KEY), Optional.empty());

    public static final Block LOG = wood("maple_log", Blocks.OAK_LOG, MapleLogBlock::new, MapColor.BROWN);
    public static final Block WOOD = wood("maple_wood", Blocks.OAK_WOOD, PillarBlock::new, MapColor.BROWN);
    public static final Block STRIPPED_LOG = wood("stripped_maple_log", Blocks.STRIPPED_OAK_LOG, PillarBlock::new);
    public static final Block STRIPPED_WOOD = wood("stripped_maple_wood", Blocks.STRIPPED_OAK_WOOD, PillarBlock::new);
    public static final Block PLANKS = wood("maple_planks", Blocks.OAK_PLANKS, Block::new);
    public static final Block STAIRS = wood("maple_stairs", Blocks.OAK_STAIRS, s -> new StairsBlock(PLANKS.getDefaultState(), s));
    public static final Block SLAB = wood("maple_slab", Blocks.OAK_SLAB, SlabBlock::new);
    public static final Block FENCE = wood("maple_fence", Blocks.OAK_FENCE, FenceBlock::new);
    public static final Block GATE = wood("maple_fence_gate", Blocks.OAK_FENCE_GATE, s -> new FenceGateBlock(MAPLE, s));
    public static final Block BUTTON = wood("maple_button", Blocks.OAK_BUTTON, s -> new ButtonBlock(BlockSetType.OAK, 30, s));
    public static final Block PLATE = wood("maple_pressure_plate", Blocks.OAK_PRESSURE_PLATE,
        s -> new PressurePlateBlock(BlockSetType.OAK, s));
    public static final Block TRAPDOOR = wood("maple_trapdoor", Blocks.OAK_TRAPDOOR, s -> new TrapdoorBlock(BlockSetType.OAK, s));
    public static final Block SHELF = wood("maple_shelf", Blocks.OAK_SHELF, ShelfBlock::new);
    public static final Block DOOR = wood("maple_door", Blocks.OAK_DOOR, s -> new DoorBlock(BlockSetType.OAK, s));
    public static final Block SIGN = wood("maple_sign", Blocks.OAK_SIGN, s -> new SignBlock(MAPLE, s));
    public static final Block WALL_SIGN = block("maple_wall_sign", s -> new WallSignBlock(MAPLE, s),
        wallSettings(Blocks.OAK_WALL_SIGN, SIGN));
    public static final Block HANGING_SIGN = wood("maple_hanging_sign", Blocks.OAK_HANGING_SIGN, s -> new HangingSignBlock(MAPLE, s));
    public static final Block WALL_HANGING_SIGN = block("maple_wall_hanging_sign", s -> new WallHangingSignBlock(MAPLE, s),
        wallSettings(Blocks.OAK_WALL_HANGING_SIGN, HANGING_SIGN));

    public static final Block LEAVES = leaves("maple_leaves", MapColor.ORANGE);
    public static final Block RED_LEAVES = leaves("red_maple_leaves", MapColor.RED);
    public static final Block GOLDEN_LEAVES = leaves("golden_maple_leaves", MapColor.YELLOW);
    public static final Block SAPLING = plant("maple_sapling", Blocks.OAK_SAPLING, s -> new SaplingBlock(TREE, s));
    public static final Block FERN = plant("woodland_fern", Blocks.BUSH, BushBlock::new);
    public static final Block GOLDENROD = plant("goldenrod", Blocks.DANDELION, s -> new FlowerBlock(StatusEffects.SATURATION, 0.35f, s));
    public static final Block POTTED_SAPLING = pot("maple_sapling", SAPLING);
    public static final Block POTTED_FERN = pot("woodland_fern", FERN);
    public static final Block POTTED_GOLDENROD = pot("goldenrod", GOLDENROD);

    public static final List<Block> TIMBER = List.of(LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD, PLANKS, STAIRS,
        SLAB, FENCE, GATE, DOOR, TRAPDOOR, BUTTON, PLATE, SHELF, SIGN, HANGING_SIGN);
    public static final List<Block> PLANTS = List.of(SAPLING, LEAVES, RED_LEAVES, GOLDEN_LEAVES, FERN, GOLDENROD);

    private static AbstractBlock.Settings wallSettings(Block base, Block sign) {
        return AbstractBlock.Settings.copy(base).mapColor(MapColor.TERRACOTTA_ORANGE)
            .lootTable(sign.getLootTableKey()).overrideTranslationKey(sign.getTranslationKey());
    }

    private static Block block(String name, Function<AbstractBlock.Settings, Block> factory, AbstractBlock.Settings settings) {
        return Blocks.register(RegistryKey.of(RegistryKeys.BLOCK, Identifier.of(Caveborn.MOD_ID, name)), factory, settings);
    }

    private static Block wood(String name, Block base, Function<AbstractBlock.Settings, Block> factory) {
        return wood(name, base, factory, MapColor.TERRACOTTA_ORANGE);
    }

    private static Block wood(String name, Block base, Function<AbstractBlock.Settings, Block> factory, MapColor color) {
        return block(name, factory, AbstractBlock.Settings.copy(base).mapColor(color));
    }

    private static Block leaves(String name, MapColor color) {
        return block(name, s -> new TintedParticleLeavesBlock(0.025f, s), AbstractBlock.Settings.copy(Blocks.OAK_LEAVES).mapColor(color));
    }

    private static Block plant(String name, Block base, Function<AbstractBlock.Settings, Block> factory) {
        return block(name, factory, AbstractBlock.Settings.copy(base));
    }

    private static Block pot(String name, Block contents) {
        return plant("potted_" + name, Blocks.POTTED_OAK_SAPLING, s -> new FlowerPotBlock(contents, s));
    }

    public static void register() {
        for (Block block : TIMBER) {
            if (block == SIGN) Items.register(block, (b, s) -> new SignItem(b, WALL_SIGN, s), new Item.Settings().maxCount(16));
            else if (block == HANGING_SIGN) Items.register(block, (b, s) -> new HangingSignItem(b, WALL_HANGING_SIGN, s), new Item.Settings().maxCount(16));
            else if (block == DOOR) Items.register(block, TallBlockItem::new);
            else Items.register(block);
        }
        PLANTS.forEach(Items::register);
        BlockEntityType.SIGN.addSupportedBlock(SIGN);
        BlockEntityType.SIGN.addSupportedBlock(WALL_SIGN);
        BlockEntityType.HANGING_SIGN.addSupportedBlock(HANGING_SIGN);
        BlockEntityType.HANGING_SIGN.addSupportedBlock(WALL_HANGING_SIGN);
        BlockEntityType.SHELF.addSupportedBlock(SHELF);
        StrippableBlockRegistry.register(LOG, STRIPPED_LOG);
        StrippableBlockRegistry.register(WOOD, STRIPPED_WOOD);
        var fire = FlammableBlockRegistry.getDefaultInstance();
        for (Block log : List.of(LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD)) fire.add(log, 5, 5);
        for (Block block : List.of(PLANKS, STAIRS, SLAB, FENCE, GATE, SHELF)) fire.add(block, 5, 20);
        for (Block leaf : List.of(LEAVES, RED_LEAVES, GOLDEN_LEAVES)) fire.add(leaf, 30, 60);
        for (Block plant : PLANTS) CompostingChanceRegistry.INSTANCE.add(plant, plant == GOLDENROD ? 0.65f : 0.3f);
    }

    private MapleBlocks() {}
}
