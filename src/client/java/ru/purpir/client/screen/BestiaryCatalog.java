package ru.purpir.client.screen;

import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.bestiary.Mail;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.MapleBlocks;
import ru.purpir.city.CitizenKind;
import ru.purpir.city.CityGear;
import ru.purpir.element.Element;
import ru.purpir.element.elements.MoonElement;
import ru.purpir.element.reactions.ReactionManager;
import ru.purpir.enchantment.SolarAwakening;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.entity.ModEntities;
import ru.purpir.item.ModItems;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static ru.purpir.engineering.Engineering.*;

final class BestiaryCatalog {
    static final String PREFIX = "bestiary.caveborn.";
    static final String HOME = "home", RECIPES = "recipes", MAIL = "mail", SOLAR = "solar";
    static final Identifier ALTAR = Identifier.of(Caveborn.MOD_ID, "textures/gui/event_altar_preview.png");
    static final Identifier AWAKENING = Identifier.of(Caveborn.MOD_ID, "textures/gui/solar_awakening.png");

    record ElementIcon(Identifier texture, String name) {
        ElementIcon(Element element) {
            this(Identifier.of(Caveborn.MOD_ID, "textures/element/" + element.getId() + ".png"),
                element.getDisplayName().getString());
        }
    }
    record Entry(String id, String title, ItemStack icon, String body, String searchAlias, List<ElementIcon> elements) {
        Entry(String id, String title, ItemStack icon, String body) {
            this(id, title, icon, body, "", List.of());
        }
    }
    final Map<String, List<Entry>> chapters = new LinkedHashMap<>();
    final Map<Item, Entry> articles = new HashMap<>();
    final Map<Item, Entry> armorPowers = new HashMap<>();
    final Map<Item, Entry> powers = new HashMap<>();
    final Map<Item, ItemStack> infused = new HashMap<>();
    final Map<String, Mail> messages = new HashMap<>();
    final Map<String, EntityType<? extends LivingEntity>> creatures = new HashMap<>();
    final Map<Item, String> groups = new HashMap<>();
    final Map<Item, String> sections = new LinkedHashMap<>();
    final Map<String, List<String>> tabs = Map.of(
        "items", List.of("tools", "materials", "loot"),
        "blocks", List.of("machines", "building", "nature"),
        RECIPES, List.of("all", "items", "blocks", "armor"),
        SOLAR, List.of("powers", "sets", "blade_dance", "guide")
    );

    static String tr(String key, Object... args) {
        return I18n.translate(PREFIX + key, args);
    }

    static String solar(String key, Object... args) {
        return I18n.translate(key, args).replace("\\n", "\n");
    }

    BestiaryCatalog(BestiaryRecipes recipes, List<Mail> inbox) {
        chapters.put(HOME, new ArrayList<>());
        chapter("start", ModItems.BESTIARY);
        chapter("items", ModItems.BAG);
        chapter("blocks", ModBlocks.TITANIUM_BLOCK);
        chapter(RECIPES, Items.CRAFTING_TABLE);
        chapter("mechanics", Items.REDSTONE);
        chapter("dungeons", Items.CHEST);
        chapter("armor", ModItems.BRONZE_CHESTPLATE);
        chapter(SOLAR, ModItems.SOLAR_CRYSTAL);
        chapter("world", Items.COMPASS);
        chapter("creatures", Items.SPIDER_EYE);
        chapter(MAIL, Items.PAPER);

        topic("start", "first", ModItems.ZINC_KNIFE);
        topic("start", "route", Items.MAP);
        topic("start", "navigation", Items.FEATHER);
        topic("start", "interface", Items.PAINTING);
        topic("start", "reading", Items.BOOK);
        topic("start", "post", Items.PAPER);
        topic("mechanics", "weeding", Items.IRON_HOE);
        topic("mechanics", "harvest", ModItems.HOGWEED_JUICE);
        topic("mechanics", "syrup", ModItems.MAPLE_SYRUP);
        topic("mechanics", "bags", ModItems.BAG);
        topic("mechanics", "veins", Items.ENCHANTED_BOOK);
        topic("mechanics", "fracture", ModItems.CRACK_HAMMER);
        topic("mechanics", "crushing", ModBlocks.CRUSHER);
        topic("mechanics", "enrichment", ModBlocks.ENRICHMENT_TABLE);
        topic("mechanics", "zombie_egg", ModItems.ZOMBIE_ELEMENT);
        topic("mechanics", "skeleton_egg", ModItems.SKELETON_ELEMENT);
        topic("mechanics", "farm", ModBlocks.AUTOMATIC_SPAWNER);
        topic("mechanics", "void", ModItems.VACUUMITE_SWORD);
        topic("mechanics", "altar", Items.RESPAWN_ANCHOR);
        topic("mechanics", "quests", Items.WRITABLE_BOOK);
        topic("mechanics", "waves", Items.SHIELD);
        topic("mechanics", "blood_moon", Items.REDSTONE_BLOCK);
        chapters.get("mechanics").add(new Entry("elements", tr("topic.elements"), new ItemStack(Items.SNOWBALL),
            tr("text.elements"), "", Element.values().stream().map(ElementIcon::new).toList()));
        reaction("roots", "root_binding", Items.VINE);
        reaction("steam", "steam_explosion", Items.BLAZE_POWDER);
        reaction("boiling", "boiling", Items.WATER_BUCKET);
        reaction("flame_bloom", "flame_bloom", Items.TORCHFLOWER);
        reaction("freeze", "freeze", Items.BLUE_ICE);
        reaction("frost_thorns", "frost_thorns", Items.SWEET_BERRIES);
        lunar("lunar_web", "roots", "root_binding", Items.GLOW_LICHEN);
        lunar("lunar_collapse", "steam", "steam_explosion", Items.END_CRYSTAL);
        lunar("lunar_boiling", "boiling", "boiling", Items.DRAGON_BREATH);
        lunar("blood_moon_bloom", "flame_bloom", "flame_bloom", Items.WITHER_ROSE);
        lunar("permafrost", "freeze", "freeze", Items.AMETHYST_CLUSTER);
        lunar("eclipse_thorns", "frost_thorns", "frost_thorns", Items.AMETHYST_SHARD);
        topic("mechanics", "effects", Items.BLAZE_ROD);
        topic("dungeons", "camp", Items.BARREL);
        topic("dungeons", "cache", ModBlocks.LOCKED_MINER_CRATE);
        topic("dungeons", "ruins", ModBlocks.CHAOS_CORE);
        topic("dungeons", "abandoned_factory", Items.BLAST_FURNACE);
        topic("dungeons", "city", Items.MAP);
        topic("dungeons", "power", Items.LEVER);
        topic("dungeons", "railway", Items.MINECART);
        topic("dungeons", "factory", Items.FURNACE);
        topic("dungeons", "guardians", Items.SKELETON_SKULL);
        topic("dungeons", "throne", Items.GOLDEN_HELMET);
        topic("dungeons", "residents", Items.EMERALD);
        topic("dungeons", "trial_freight", ModBlocks.CONVEYOR);
        topic("dungeons", "trial_switchboard", Items.REDSTONE_LAMP);
        topic("dungeons", "trial_forklift", Items.BARREL);
        topic("dungeons", "trial_ice", Items.BLUE_ICE);
        topic("dungeons", "trial_laser", Items.SPYGLASS);
        topic("dungeons", "trial_echo", Items.NOTE_BLOCK);
        topic("dungeons", "trial_safe", Items.TRIPWIRE_HOOK);
        topic("dungeons", "trial_loom", Items.PAPER);
        topic("dungeons", "trial_towers", Items.IRON_CHAIN);
        topic("dungeons", "trial_slider", Items.PISTON);
        topic("dungeons", "trial_mines", Items.TNT);
        topic("dungeons", "trial_circuit", Items.COPPER_GRATE);
        topic("dungeons", "trial_scales", Items.HEAVY_WEIGHTED_PRESSURE_PLATE);
        topic("dungeons", "trial_bridge", Items.IRON_TRAPDOOR);
        topic("dungeons", "trial_archive", Items.BOOK);
        topic("world", "overworld", ModBlocks.ZINC_ORE);
        topic("world", "end", ModBlocks.BRONZE_ORE);
        topic("world", "amethyst", Items.AMETHYST_SHARD);
        topic("world", "maple_forest", MapleBlocks.LEAVES);
        topic("world", "river_bridge", Items.OAK_FENCE);
        topic("world", "labyrinths", Items.DEEPSLATE);
        topic("world", "flora", ModBlocks.SOLAR_IRIS);
        topic("world", "tumbleweed", Items.DEAD_BUSH);
        topic("world", "wind", Items.FEATHER);
        topic("world", "sandstorm", Items.SAND);
        topic("world", "weed", ModItems.FIBER);
        topic("world", "hogweed", ModItems.HOGWEED_JUICE);
        topic("armor", "bronze", ModItems.BRONZE_HELMET);
        topic("armor", "alloy", ModItems.NETHERITE_TITANIUM_HELMET);
        topic("armor", "workwear", Items.LANTERN);

        for (var kind : CitizenKind.values()) {
            creatures.put(kind.id, kind.type);
            Item icon = switch (kind) {
                case LOST_MINER -> Items.IRON_PICKAXE;
                case POWDER_MINER -> Items.GUNPOWDER;
                case CAVE_STALKER -> Items.ENDER_EYE;
                case RUST_AUTOMATON -> Items.COPPER_INGOT;
                case BLIGHTED_MINER -> Items.POISONOUS_POTATO;
                case GEAR_SPIDER -> Items.SPIDER_EYE;
                case WAREHOUSE_WARDEN -> CityGear.WARDEN_SEAL;
                case MAD_ENGINEER -> CityGear.ENGINEER_SEAL;
                case DEEP_BORER -> CityGear.BORER_SEAL;
                case MINER_KING -> CityGear.CROWN;
                case MINER_RESIDENT -> Items.COAL;
                case CITY_TRADER -> Items.EMERALD;
                case CITY_SMITH -> Items.ANVIL;
                case CITY_ENGINEER -> CityGear.HELMET;
            };
            chapters.get("creatures").add(new Entry(kind.id, kind.type.getName().getString(),
                new ItemStack(icon), tr("mob." + kind.id)));
        }
        creature("war_machine", Items.GRINDSTONE, ru.purpir.factory.WarMachine.TYPE);
        creature("repair_crystal", Items.PRISMARINE_CRYSTALS, ru.purpir.factory.WarMachine.CRYSTAL);
        creature("firefly", ModItems.FIREFLY_JAR, ModEntities.CAVE_FIREFLY);
        creature("frostwalker", Items.PACKED_ICE, ModEntities.FROSTWALKER);
        creature("ashwalker", Items.MAGMA_BLOCK, ModEntities.ASHWALKER);
        creature("solar_miner", ModItems.BRONZE_CHESTPLATE, ModEntities.SOLAR_MINER);
        creature("solar_double", Items.CHAINMAIL_CHESTPLATE, ModEntities.SOLAR_DOUBLE);
        topic("creatures", "soul", ModItems.BRONZE_AXE);
        topic("creatures", "rift", ModBlocks.CHAOS_CORE);

        // These shelves follow survival progression. Technical blocks, creative eggs and
        // individual parts of structures do not become pages when registered.
        survivalShelves();
        var outputs = new LinkedHashSet<>(sections.keySet());
        outputs.retainAll(recipes.outputs);
        outputs.addAll(recipes.outputs);
        for (var item : outputs) {
            var stack = new ItemStack(item);
            chapters.get(RECIPES).add(new Entry(Registries.ITEM.getId(item).toString(), stack.getName().getString(), stack, ""));
        }
        solarChapters();
        for (var mail : inbox) {
            messages.put(mail.id(), mail);
            String key = "mail." + mail.id();
            String date = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(mail.received()));
            chapters.get(MAIL).add(new Entry(mail.id(), tr(key + ".title"), new ItemStack(Items.PAPER),
                tr("mail.author", "CaveBorn") + "\n" + tr("mail.date", date) + "\n\n" + tr(key + ".body")));
        }
    }

    private void survivalShelves() {
        shelf("blocks","machines",ModBlocks.ENGINEERING_BENCH);
        shelf("items","tools",HAMMER,GRAVITY,CHAIN,MINI,FIST,TESLA,SAW,RAIL,CRYSTAL);
        shelf("items","materials",CORE,GEAR,COOLING,POWER,SPEED,PIERCE);
        shelf("blocks", "building", MapleBlocks.TIMBER.toArray(ItemConvertible[]::new));
        shelf("blocks", "nature", MapleBlocks.PLANTS.toArray(ItemConvertible[]::new));
        shelf("items", "tools", ModItems.ZINC_KNIFE, ModItems.BAG, ModItems.CRACK_HAMMER, ModItems.VACUUMITE_MAGNET,
            ModItems.VACUUMITE_PICKAXE, ModItems.VACUUMITE_BOW,
            ModItems.BRONZE_PICKAXE, ModItems.BRONZE_AXE, ModItems.BRONZE_SHOVEL, ModItems.BRONZE_HOE,
            ModItems.NETHERITE_TITANIUM_PICKAXE, ModItems.NETHERITE_TITANIUM_AXE,
            ModItems.NETHERITE_TITANIUM_SHOVEL, ModItems.NETHERITE_TITANIUM_HOE,
            ModItems.BRONZE_SWORD, ModItems.VACUUMITE_SWORD, ModItems.ELEMENTAL_SWORD, ModItems.NETHERITE_TITANIUM_SWORD,
            CityGear.DRILL, ModItems.MINERS_CHALK, ModItems.CAVE_ROPE, ModItems.BESTIARY, ModItems.JAR, ModItems.FIREFLY_JAR);
        shelf("items", "materials", ModItems.ZINC_INGOT, ModItems.COBALT_INGOT, ModItems.TITANIUM_INGOT,
            ModItems.TITANIUM_NUGGET, ModItems.TITANIUM_STICK,
            ModItems.FIRE_ELEMENT, ModItems.WATER_ELEMENT, ModItems.ICE_ELEMENT, ModItems.GRASS_ELEMENT, ModItems.MOON_ELEMENT,
            ModItems.NETHERITE_TITANIUM_INGOT, ModItems.BRONZE_INGOT, ModItems.VACUUMITE_INGOT,
            ModItems.LIMESTONE_DUST, ModItems.OBSIDIAN_PLATE, ModItems.CRYSTAL_DUST,
            ModItems.ENRICHED_CRYSTAL_DUST, ModItems.GLASS_EGG_SHELL, ModItems.EGG_SHELL,
            ModItems.ENRICHED_EGG_SHELL, ModItems.SOUL_CORE, ModItems.ZOMBIE_ELEMENT, ModItems.SKELETON_ELEMENT,
            ModItems.ENDER_PEARL_SHARD, CityGear.FUSE, ModItems.SOLAR_CRYSTAL);
        shelf("items", "loot", ModItems.FIBER, ModItems.HOGWEED_JUICE, ModItems.MAPLE_SAP, ModItems.MAPLE_SYRUP,
            ModItems.CHOCOLATE_BAR, ModItems.ZOMBIE_PARTICLE, ModItems.SKELETON_PARTICLE, ModItems.RUSTED_MINER_KEY, CityGear.PICK,
            ModItems.RAW_ZINC, ModItems.RAW_COBALT, ModItems.RAW_TITANIUM, ModItems.RAW_BRONZE, ModItems.RAW_VACUUMITE,
            CityGear.PACK, CityGear.ROYAL_PICKAXE, CityGear.VAULT_KEY, CityGear.CORE, CityGear.BLUEPRINT,
            CityGear.ANCIENT_CRYSTAL, CityGear.WARDEN_SEAL, CityGear.ENGINEER_SEAL, CityGear.BORER_SEAL);
        shelf("blocks", "machines", ModBlocks.CRUSHER, ModBlocks.COOKING_POT, ModBlocks.AUTOMATIC_SPAWNER,
            ModBlocks.ENRICHMENT_TABLE, ModBlocks.CONVEYOR,
            ModBlocks.IRON_CASING, ModBlocks.COBALT_CASING, ModBlocks.REINFORCED_OBSIDIAN,
            ModBlocks.AUTOMATIC_PLAYBACK_BLOCK, ModBlocks.VOID_LANTERN, ModBlocks.HOGWEED_PASTE);
        for (var metal : ModBlocks.METALS) {
            shelf("blocks", "building", metal.base(), metal.stairs(), metal.slab(), metal.grate(),
                metal.bars(), metal.door(), metal.trapdoor());
        }
        shelf("blocks", "nature", ModBlocks.ZINC_ORE, ModBlocks.DEEPSLATE_ZINC_ORE, ModBlocks.DEEPSLATE_COBALT_ORE,
            ModBlocks.TITANIUM_ORE, ModBlocks.DEEPSLATE_TITANIUM_ORE, ModBlocks.BRONZE_ORE, ModBlocks.VACUUMITE_ORE,
            ModBlocks.ASHEN_LIMESTONE, ModBlocks.DEEP_GRANITE, ModBlocks.CRYSTAL_GROWTH, ModBlocks.SOLAR_IRIS,
            ModBlocks.VOID_EYE_PLANT);
        shelf("armor", "bronze", ModItems.BRONZE_HELMET, ModItems.BRONZE_CHESTPLATE,
            ModItems.BRONZE_LEGGINGS, ModItems.BRONZE_BOOTS);
        shelf("armor", "alloy", ModItems.NETHERITE_TITANIUM_HELMET, ModItems.NETHERITE_TITANIUM_CHESTPLATE,
            ModItems.NETHERITE_TITANIUM_LEGGINGS, ModItems.NETHERITE_TITANIUM_BOOTS);
        shelf("armor", "workwear", CityGear.HELMET, CityGear.BOOTS, CityGear.CROWN);
    }

    private void shelf(String chapter, String group, ItemConvertible... items) {
        for (var value : items) {
            Item item = value.asItem();
            var id = Registries.ITEM.getId(item).getPath();
            var stack = new ItemStack(item);
            String body = tr("entry." + id);
            if (item == ModItems.FIRE_ELEMENT || item == ModItems.WATER_ELEMENT || item == ModItems.ICE_ELEMENT
                    || item == ModItems.GRASS_ELEMENT || item == ModItems.MOON_ELEMENT) {
                body += "\n\n" + tr("element_loot");
            }
            var article = new Entry(id, stack.getName().getString(), stack, body);
            articles.put(item, article);
            groups.put(item, group);
            sections.put(item, chapter);
            chapters.get(chapter).add(article);
        }
    }

    String group(String chapter, Entry e) {
        Item item = e.icon.getItem();
        return switch (chapter) {
            case SOLAR -> armorPowers.get(item) == e ? "sets" : e.id().equals("blade_dance") ? "blade_dance" : powers.get(item) == e ? "powers" : "guide";
            case RECIPES -> sections.getOrDefault(item, "items");
            default -> groups.get(item);
        };
    }

    private void chapter(String id, ItemConvertible icon) {
        chapters.put(id, new ArrayList<>());
        chapters.get(HOME).add(new Entry(id, tr("chapter." + id), new ItemStack(icon), ""));
    }

    private void creature(String id, ItemConvertible icon, EntityType<? extends LivingEntity> type) {
        creatures.put(id, type);
        topic("creatures", id, icon);
    }

    private void topic(String chapter, String id, ItemConvertible icon) {
        chapters.get(chapter).add(new Entry(id, tr("topic." + id), new ItemStack(icon), tr("text." + id)));
    }

    private void reaction(String id, String reactionId, Item icon) {
        var reaction = ReactionManager.byId(reactionId);
        var elements = reaction.getRequiredElements().stream().map(ElementIcon::new).toList();
        chapters.get("mechanics").add(new Entry(id, reaction.getDisplayName().getString(),
            new ItemStack(icon), tr("text." + id), tr("topic." + id), elements));
    }

    private void lunar(String id, String topic, String baseId, Item icon) {
        var base = ReactionManager.byId(baseId);
        var elements = new ArrayList<>(base.getRequiredElements());
        elements.add(MoonElement.INSTANCE);
        String aliases = tr("topic." + topic) + " + " + MoonElement.INSTANCE.getDisplayName().getString()
            + " " + base.getDisplayName().getString();
        chapters.get("mechanics").add(new Entry(id, I18n.translate("reaction.caveborn." + id),
            new ItemStack(icon), tr("text." + id), aliases, elements.stream().map(ElementIcon::new).toList()));
    }

    private void solarChapters() {
        var list = chapters.get(SOLAR);
        for (var section : SolarInfusionGuideScreen.SECTIONS) {
            String id = section.titleKey().substring(section.titleKey().lastIndexOf('.') + 1);
            String body = solar(section.contentKey(), SolarAwakening.LEVEL_COST);
            if (id.equals("crafting")) body += "\n\n" + tr("anvil");
            if (id.equals("event_altar")) body += "\n\n" + tr("text.altar");
            list.add(new Entry(id, solar(section.titleKey()), new ItemStack(switch (id) {
                case "event_altar" -> Items.RESPAWN_ANCHOR;
                case "crafting" -> Items.ANVIL;
                case "indicator" -> Items.CLOCK;
                case "awakening" -> Items.TRIDENT;
                case "infusion" -> Items.DIAMOND_SWORD;
                case "blade_dance" -> Items.GOLDEN_SWORD;
                case "crystal" -> Items.AMETHYST_SHARD;
                case "cooldowns" -> Items.REPEATER;
                default -> ModItems.SOLAR_CRYSTAL;
            }), body));
        }
        var crystal = new ItemStack(ModItems.SOLAR_CRYSTAL);
        for (var set : ru.purpir.solar.ArmorSet.values()) {
            StringBuilder alias = new StringBuilder();
            for (var piece : set.pieces) alias.append(piece.getName().getString()).append(' ');
            for (int level : new int[]{1, 2, 4}) alias.append(solar(set.key + "." + level)).append(' ');
            var entry = new Entry(set.key, solar(set.key), new ItemStack(set.pieces.get(1)),
                "", alias.toString(), List.of());
            for (var piece : set.pieces) {
                armorPowers.put(piece, entry);
                infused.put(piece, SolarInfusionSystem.infuseSword(new ItemStack(piece), crystal));
            }
            list.add(entry);
        }
        for (var ability : SolarInfusionGuideScreen.ABILITIES) {
            String body = solar(ability.contentKey());
            var entry = new Entry(ability.titleKey(), solar(ability.titleKey()), ability.icon(), body);
            powers.put(ability.icon().getItem(), entry);
            infused.put(ability.icon().getItem(), SolarInfusionSystem.infuseSword(ability.icon(), crystal));
            list.add(entry);
        }
    }
}
