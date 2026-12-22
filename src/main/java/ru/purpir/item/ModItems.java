package ru.purpir.item;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.component.type.ConsumableComponents;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.item.BowItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.item.equipment.EquipmentType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import ru.purpir.Caveborn;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.MapleBlocks;
import ru.purpir.enchantment.SolarAwakening;
import ru.purpir.enchantment.SolarInfusionContentRegistry;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.entity.ModEntities;

import java.util.function.Function;

public class ModItems {
    // Misc Items
    public static final Item FIBER = registerItem("fiber", Item::new, new Item.Settings());
    // Solar Crystal
    public static final Item SOLAR_CRYSTAL = registerItem("solar_crystal", Item::new, new Item.Settings());
    public static final Item SOLAR_INFUSION_GUIDE = registerItem("solar_infusion_guide", Item::new, new Item.Settings().maxCount(1));
    public static final Item BESTIARY = registerItem("bestiary", Item::new, new Item.Settings().maxCount(1));
    public static final Item JAR = registerItem("jar", Item::new, new Item.Settings().maxCount(1));
    public static final Item FIREFLY_JAR = registerItem("firefly_jar", FireflyJarItem::new, new Item.Settings().maxCount(1));
    public static final Item FROSTWALKER_SPAWN_EGG = registerItem("frostwalker_spawn_egg",
        SpawnEggItem::new, new Item.Settings().spawnEgg(ModEntities.FROSTWALKER));
    public static final Item ASHWALKER_SPAWN_EGG = registerItem("ashwalker_spawn_egg",
        SpawnEggItem::new, new Item.Settings().spawnEgg(ModEntities.ASHWALKER));
    public static final Item RUSTED_MINER_KEY = registerItem("rusted_miner_key", Item::new, new Item.Settings());
    public static final Item HOGWEED_JUICE = registerItem("hogweed_juice", HogweedJuiceItem::new, new Item.Settings().maxCount(16));
    public static final Item MAPLE_SAP = registerItem("maple_sap", Item::new, new Item.Settings().maxCount(16));
    public static final Item MAPLE_SYRUP = registerItem("maple_syrup", Item::new, new Item.Settings().maxCount(16)
        .food(new FoodComponent.Builder().nutrition(12).saturationModifier(0.8f).build(),
            ConsumableComponents.drink().sound(SoundEvents.ITEM_HONEY_BOTTLE_DRINK).build())
        .useRemainder(Items.GLASS_BOTTLE).recipeRemainder(Items.GLASS_BOTTLE));
    public static final Item CHOCOLATE_BAR = registerItem("chocolate_bar", Item::new, new Item.Settings()
        .food(new FoodComponent.Builder().nutrition(5).saturationModifier(0.6f).build()));
    public static final Item BAG = registerItem("bag", BagItem::new, new Item.Settings().maxCount(1));
    public static final Item CRACK_HAMMER = registerItem("crack_hammer", CrackHammerItem::new,
        new Item.Settings().pickaxe(ModToolMaterials.CRACK_HAMMER, 4.0F, -3.2F));
    
    // Bronze Items
    public static final Item BRONZE_INGOT = registerItem("bronze_ingot", Item::new, new Item.Settings());
    public static final Item RAW_BRONZE = registerItem("raw_bronze", Item::new, new Item.Settings());
    
    public static final Item BRONZE_SWORD = registerItem("bronze_sword", Item::new, 
        new Item.Settings().sword(ModToolMaterials.BRONZE, 3, -2.4f));
    public static final Item BRONZE_PICKAXE = registerItem("bronze_pickaxe", Item::new, 
        new Item.Settings().pickaxe(ModToolMaterials.BRONZE, 1, -2.8f));
    public static final Item BRONZE_AXE = registerItem("bronze_axe", Item::new, 
        new Item.Settings().axe(ModToolMaterials.BRONZE, 5, -3.0f));
    public static final Item BRONZE_SHOVEL = registerItem("bronze_shovel", Item::new, 
        new Item.Settings().shovel(ModToolMaterials.BRONZE, 1.5f, -3.0f));
    public static final Item BRONZE_HOE = registerItem("bronze_hoe", 
        settings -> new HoeItem(ModToolMaterials.BRONZE, -3, 0.0f, settings), 
        new Item.Settings());
    
    public static final Item BRONZE_HELMET = registerItem("bronze_helmet", Item::new,
        new Item.Settings().armor(ModArmorMaterials.BRONZE, EquipmentType.HELMET));
    public static final Item BRONZE_CHESTPLATE = registerItem("bronze_chestplate", Item::new,
        new Item.Settings().armor(ModArmorMaterials.BRONZE, EquipmentType.CHESTPLATE));
    public static final Item BRONZE_LEGGINGS = registerItem("bronze_leggings", Item::new,
        new Item.Settings().armor(ModArmorMaterials.BRONZE, EquipmentType.LEGGINGS));
    public static final Item BRONZE_BOOTS = registerItem("bronze_boots", Item::new,
        new Item.Settings().armor(ModArmorMaterials.BRONZE, EquipmentType.BOOTS));

    // Titanium Items
    public static final Item TITANIUM_INGOT = registerItem("titanium_ingot", Item::new, new Item.Settings());
    public static final Item TITANIUM_NUGGET = registerItem("titanium_nugget", Item::new, new Item.Settings());
    public static final Item TITANIUM_STICK = registerItem("titanium_stick", Item::new, new Item.Settings());
    public static final Item RAW_TITANIUM = registerItem("raw_titanium", Item::new, new Item.Settings());

    // Cobalt Items
    public static final Item COBALT_INGOT = registerItem("cobalt_ingot", Item::new, new Item.Settings());
    public static final Item RAW_COBALT = registerItem("raw_cobalt", Item::new, new Item.Settings());

    // Zinc Items
    public static final Item ZINC_INGOT = registerItem("zinc_ingot", Item::new, new Item.Settings());
    public static final Item RAW_ZINC = registerItem("raw_zinc", Item::new, new Item.Settings());
    public static final Item ZINC_KNIFE = registerItem("zinc_knife", Item::new,
        new Item.Settings().sword(ModToolMaterials.ZINC, 4, -1.6f));
    
    // Vacuumite Items
    public static final Item VACUUMITE_INGOT = registerItem("vacuumite_ingot", Item::new, new Item.Settings());
    public static final Item RAW_VACUUMITE = registerItem("raw_vacuumite", Item::new, new Item.Settings());
    public static final Item VACUUMITE_MAGNET = registerItem("vacuumite_magnet", Item::new, new Item.Settings().maxCount(1).maxDamage(300));
    public static final Item FIRE_ELEMENT = registerItem("fire_element", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item WATER_ELEMENT = registerItem("water_element", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item ICE_ELEMENT = registerItem("ice_element", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item GRASS_ELEMENT = registerItem("grass_element", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item MOON_ELEMENT = registerItem("moon_element", Item::new, new Item.Settings().rarity(Rarity.EPIC));
    public static final Item ELEMENTAL_SWORD = registerItem("elemental_sword", Item::new,
        new Item.Settings().sword(ModToolMaterials.VACUUMITE, 5, -2.4f).maxDamage(3500)
            .rarity(net.minecraft.util.Rarity.EPIC));
    public static final Item VACUUMITE_SWORD = registerItem("vacuumite_sword", Item::new,
        new Item.Settings().sword(ModToolMaterials.VACUUMITE, 3, -2.4f));
    public static final Item VACUUMITE_PICKAXE = registerItem("vacuumite_pickaxe", VacuumitePickaxeItem::new,
        new Item.Settings().pickaxe(ModToolMaterials.VACUUMITE, 1, -2.8f));
    public static final Item VACUUMITE_BOW = registerItem("vacuumite_bow", BowItem::new,
        new Item.Settings().maxDamage(768).enchantable(10).repairable(ModTags.Items.VACUUMITE_REPAIR));
    public static final Item LIMESTONE_DUST = registerItem("limestone_dust", Item::new, new Item.Settings());
    public static final Item MINERS_CHALK = registerItem("miners_chalk", MinersChalkItem::new, new Item.Settings().maxDamage(128));
    public static final Item CAVE_ROPE = registerItem("cave_rope", CaveRopeItem::new,
        new Item.Settings().maxDamage(CaveRopeItem.LENGTH));
    public static final Item CRYSTAL_DUST = registerItem("crystal_dust", Item::new, new Item.Settings());
    public static final Item ENDER_PEARL_SHARD = registerItem("ender_pearl_shard", Item::new, new Item.Settings());
    public static final Item OBSIDIAN_PLATE = registerItem("obsidian_plate", Item::new, new Item.Settings());
    public static final Item GLASS_EGG_SHELL = registerItem("glass_egg_shell", Item::new, new Item.Settings());
    public static final Item ENRICHED_CRYSTAL_DUST = registerItem("enriched_crystal_dust", Item::new, new Item.Settings());
    public static final Item EGG_SHELL = registerItem("egg_shell", Item::new, new Item.Settings());
    public static final Item ENRICHED_EGG_SHELL = registerItem("enriched_egg_shell", Item::new,
        new Item.Settings().rarity(Rarity.RARE));
    public static final Item SOUL_CORE = registerItem("soul_core", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item ZOMBIE_PARTICLE = registerItem("zombie_particle", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item ZOMBIE_ELEMENT = registerItem("zombie_element", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item SKELETON_PARTICLE = registerItem("skeleton_particle", Item::new, new Item.Settings().rarity(Rarity.RARE));
    public static final Item SKELETON_ELEMENT = registerItem("skeleton_element", Item::new, new Item.Settings().rarity(Rarity.RARE));

    // Netherite Titanium Items
    public static final Item NETHERITE_TITANIUM_INGOT = registerItem("netherite_titanium_ingot", 
        Item::new, new Item.Settings().fireproof());
    
    public static final Item NETHERITE_TITANIUM_SWORD = registerItem("netherite_titanium_sword", Item::new, 
        new Item.Settings().fireproof().sword(ModToolMaterials.NETHERITE_TITANIUM, 3, -2.4f));
    public static final Item NETHERITE_TITANIUM_PICKAXE = registerItem("netherite_titanium_pickaxe", Item::new, 
        new Item.Settings().fireproof().pickaxe(ModToolMaterials.NETHERITE_TITANIUM, 1, -2.8f));
    public static final Item NETHERITE_TITANIUM_AXE = registerItem("netherite_titanium_axe", Item::new, 
        new Item.Settings().fireproof().axe(ModToolMaterials.NETHERITE_TITANIUM, 5, -3.0f));
    public static final Item NETHERITE_TITANIUM_SHOVEL = registerItem("netherite_titanium_shovel", Item::new, 
        new Item.Settings().fireproof().shovel(ModToolMaterials.NETHERITE_TITANIUM, 1.5f, -3.0f));
    public static final Item NETHERITE_TITANIUM_HOE = registerItem("netherite_titanium_hoe", 
        settings -> new HoeItem(ModToolMaterials.NETHERITE_TITANIUM, -4, 0.0f, settings), 
        new Item.Settings().fireproof());
    
    public static final Item NETHERITE_TITANIUM_HELMET = registerItem("netherite_titanium_helmet", Item::new,
        new Item.Settings().fireproof().armor(ModArmorMaterials.NETHERITE_TITANIUM, EquipmentType.HELMET));
    public static final Item NETHERITE_TITANIUM_CHESTPLATE = registerItem("netherite_titanium_chestplate", Item::new,
        new Item.Settings().fireproof().armor(ModArmorMaterials.NETHERITE_TITANIUM, EquipmentType.CHESTPLATE));
    public static final Item NETHERITE_TITANIUM_LEGGINGS = registerItem("netherite_titanium_leggings", Item::new,
        new Item.Settings().fireproof().armor(ModArmorMaterials.NETHERITE_TITANIUM, EquipmentType.LEGGINGS));
    public static final Item NETHERITE_TITANIUM_BOOTS = registerItem("netherite_titanium_boots", Item::new,
        new Item.Settings().fireproof().armor(ModArmorMaterials.NETHERITE_TITANIUM, EquipmentType.BOOTS));

    public static final RegistryKey<ItemGroup> CAVEBORN_GROUP = RegistryKey.of(RegistryKeys.ITEM_GROUP, 
        Identifier.of(Caveborn.MOD_ID, "caveborn_group"));
    public static final RegistryKey<ItemGroup> INFUSED_ITEMS_GROUP = RegistryKey.of(RegistryKeys.ITEM_GROUP,
        Identifier.of(Caveborn.MOD_ID, "infused_items_group"));

    public static Item registerItem(String name, Function<Item.Settings, Item> factory, Item.Settings settings) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(Caveborn.MOD_ID, name));
        return Registry.register(Registries.ITEM, key, factory.apply(settings.registryKey(key)));
    }

    public static void registerModItems() {
        Caveborn.LOGGER.info("Registering Mod Items for " + Caveborn.MOD_ID);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> {
            entries.add(FROSTWALKER_SPAWN_EGG);
            entries.add(ASHWALKER_SPAWN_EGG);
        });
        
        Registry.register(Registries.ITEM_GROUP, CAVEBORN_GROUP,
            FabricItemGroup.builder()
                .icon(() -> new ItemStack(NETHERITE_TITANIUM_INGOT))
                .displayName(Text.translatable("itemGroup.caveborn.caveborn_group"))
                .entries((context, entries) -> {
                    // Misc
                    entries.add(FIBER);
                    entries.add(BAG);
                    entries.add(CRACK_HAMMER);
                    entries.add(SOLAR_CRYSTAL);
                    entries.add(BESTIARY);
                    entries.add(JAR);
                    entries.add(FIREFLY_JAR);
                    entries.add(FROSTWALKER_SPAWN_EGG);
                    entries.add(ASHWALKER_SPAWN_EGG);
                    entries.add(RUSTED_MINER_KEY);
                    entries.add(HOGWEED_JUICE);
                    entries.add(MAPLE_SAP);
                    entries.add(ModBlocks.COOKING_POT);
                    entries.add(MAPLE_SYRUP);
                    entries.add(CHOCOLATE_BAR);
                    entries.add(ModBlocks.HOGWEED_PASTE);
                    entries.add(ModBlocks.SOLAR_IRIS);
                    MapleBlocks.TIMBER.forEach(entries::add);
                    MapleBlocks.PLANTS.forEach(entries::add);
                    // Bronze
                    entries.add(ModBlocks.BRONZE_ORE);
                    ModBlocks.BRONZE.all().forEach(entries::add);
                    entries.add(BRONZE_INGOT);
                    entries.add(RAW_BRONZE);
                    entries.add(BRONZE_SWORD);
                    entries.add(BRONZE_PICKAXE);
                    entries.add(BRONZE_AXE);
                    entries.add(BRONZE_SHOVEL);
                    entries.add(BRONZE_HOE);
                    entries.add(BRONZE_HELMET);
                    entries.add(BRONZE_CHESTPLATE);
                    entries.add(BRONZE_LEGGINGS);
                    entries.add(BRONZE_BOOTS);
                    // Titanium
                    entries.add(ModBlocks.TITANIUM_ORE);
                    entries.add(ModBlocks.DEEPSLATE_TITANIUM_ORE);
                    ModBlocks.TITANIUM.all().forEach(entries::add);
                    entries.add(TITANIUM_INGOT);
                    entries.add(TITANIUM_NUGGET);
                    entries.add(TITANIUM_STICK);
                    entries.add(RAW_TITANIUM);
                    // Cobalt
                    entries.add(ModBlocks.COBALT_ORE);
                    entries.add(ModBlocks.DEEPSLATE_COBALT_ORE);
                    ModBlocks.COBALT.all().forEach(entries::add);
                    entries.add(COBALT_INGOT);
                    entries.add(RAW_COBALT);
                    // Zinc
                    entries.add(ModBlocks.ZINC_ORE);
                    entries.add(ModBlocks.DEEPSLATE_ZINC_ORE);
                    ModBlocks.ZINC.all().forEach(entries::add);
                    entries.add(ZINC_INGOT);
                    entries.add(RAW_ZINC);
                    entries.add(ZINC_KNIFE);
                    // Vacuumite
                    entries.add(ModBlocks.VACUUMITE_ORE);
                    ModBlocks.VACUUMITE.all().forEach(entries::add);
                    entries.add(VACUUMITE_INGOT);
                    entries.add(RAW_VACUUMITE);
                    entries.add(VACUUMITE_MAGNET);
                    entries.add(VACUUMITE_SWORD);
                    entries.add(VACUUMITE_PICKAXE);
                    entries.add(VACUUMITE_BOW);
                    entries.add(FIRE_ELEMENT);
                    entries.add(WATER_ELEMENT);
                    entries.add(ICE_ELEMENT);
                    entries.add(GRASS_ELEMENT);
                    entries.add(MOON_ELEMENT);
                    entries.add(ELEMENTAL_SWORD);
                    // Natural stone
                    entries.add(ModBlocks.DEEP_GRANITE);
                    entries.add(ModBlocks.ASHEN_LIMESTONE);
                    entries.add(LIMESTONE_DUST);
                    entries.add(MINERS_CHALK);
                    entries.add(CAVE_ROPE);
                    entries.add(CRYSTAL_DUST);
                    entries.add(ENDER_PEARL_SHARD);
                    entries.add(ModBlocks.IRON_CASING);
                    entries.add(ModBlocks.COBALT_CASING);
                    entries.add(ModBlocks.REINFORCED_OBSIDIAN);
                    entries.add(ModBlocks.AUTOMATIC_PLAYBACK_BLOCK);
                    entries.add(ModBlocks.CRUSHER);
                    entries.add(ModBlocks.ENRICHMENT_TABLE);
                    entries.add(ModBlocks.CONVEYOR);
                    entries.add(ModBlocks.ENGINEERING_BENCH);
                    ru.purpir.engineering.Engineering.ITEMS.forEach(entries::add);
                    entries.add(ModBlocks.CRYSTAL_GROWTH);
                    entries.add(ModBlocks.VOID_EYE_PLANT);
                    entries.add(ModBlocks.VOID_LANTERN);
                    entries.add(ModBlocks.LOCKED_MINER_CRATE);
                    entries.add(ModBlocks.CHAOS_CORE);
                    entries.add(ModBlocks.AUTOMATIC_SPAWNER);
                    entries.add(ModBlocks.LASER_TRANSMITTER);
                    entries.add(OBSIDIAN_PLATE);
                    entries.add(GLASS_EGG_SHELL);
                    entries.add(ENRICHED_CRYSTAL_DUST);
                    entries.add(EGG_SHELL);
                    entries.add(ENRICHED_EGG_SHELL);
                    entries.add(SOUL_CORE);
                    entries.add(ZOMBIE_PARTICLE);
                    entries.add(ZOMBIE_ELEMENT);
                    entries.add(SKELETON_PARTICLE);
                    entries.add(SKELETON_ELEMENT);
                    // Netherite Titanium
                    ModBlocks.NETHERITE_TITANIUM.all().forEach(entries::add);
                    entries.add(NETHERITE_TITANIUM_INGOT);
                    entries.add(NETHERITE_TITANIUM_SWORD);
                    entries.add(NETHERITE_TITANIUM_PICKAXE);
                    entries.add(NETHERITE_TITANIUM_AXE);
                    entries.add(NETHERITE_TITANIUM_SHOVEL);
                    entries.add(NETHERITE_TITANIUM_HOE);
                    entries.add(NETHERITE_TITANIUM_HELMET);
                    entries.add(NETHERITE_TITANIUM_CHESTPLATE);
                    entries.add(NETHERITE_TITANIUM_LEGGINGS);
                    entries.add(NETHERITE_TITANIUM_BOOTS);
                })
                .build());

        Registry.register(Registries.ITEM_GROUP, INFUSED_ITEMS_GROUP,
            FabricItemGroup.builder()
                .icon(() -> createInfusedStack(new ItemStack(Items.STONE_SWORD)))
                .displayName(Text.translatable("itemGroup.caveborn.infused_items_group"))
                .entries((context, entries) -> {
                    ItemStack crystal = new ItemStack(SOLAR_CRYSTAL);
                    for (Item item : Registries.ITEM) {
                        ItemStack baseStack = new ItemStack(item);
                        if (SolarInfusionContentRegistry.hasContent(baseStack) &&
                            SolarInfusionSystem.canInfuse(baseStack, crystal)) {
                            ItemStack infusedStack = SolarInfusionSystem.infuseSword(baseStack, crystal);
                            if (!infusedStack.isEmpty()) {
                                addInfusedVariants(entries, infusedStack);
                            }
                        }
                    }
                })
                .build());
    }

    private static void addInfusedVariants(ItemGroup.Entries entries, ItemStack infusedStack) {
        entries.add(infusedStack);
        if (!SolarAwakening.supports(infusedStack)) {
            return;
        }

        ItemStack previous = infusedStack;
        for (int rank = 1; rank <= SolarAwakening.MAX_RANK; rank++) {
            previous = SolarAwakening.combine(previous, previous);
            entries.add(previous);
        }
    }

    private static ItemStack createInfusedStack(ItemStack stack) {
        ItemStack infusedStack = SolarInfusionSystem.infuseSword(stack, new ItemStack(SOLAR_CRYSTAL));
        return infusedStack.isEmpty() ? stack : infusedStack;
    }
}
