package ru.purpir.engineering;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.*;
import net.minecraft.util.math.random.Random;
import ru.purpir.component.ModComponents;
import java.util.*;
import static ru.purpir.item.ModItems.*;

public final class Engineering {
    public static final ScreenHandlerType<BenchHandler> BENCH = Registry.register(Registries.SCREEN_HANDLER,
        Identifier.of("caveborn","engineering_bench"), new ScreenHandlerType<>(BenchHandler::new, FeatureFlags.VANILLA_FEATURES));
    public static final Item CORE = registerItem("machine_core",Item::new,new Item.Settings().rarity(Rarity.EPIC));
    public static final Item GEAR = registerItem("titanium_gear",Item::new,new Item.Settings());
    public static final Item COOLING = module("cooling_module"), POWER = module("power_module"),
        SPEED = module("speed_module"), PIERCE = module("piercing_module");
    public static final List<Item> MODULES = List.of(COOLING,POWER,SPEED,PIERCE);
    public static final Item HAMMER = weapon("mechanical_hammer"), GRAVITY = weapon("gravity_gun"),
        CHAIN = weapon("chain_blade"), MINI = weapon("titanium_minigun"), FIST = weapon("pneumatic_glove"),
        TESLA = weapon("tesla_gun"), SAW = weapon("circular_saw"), RAIL = weapon("railgun");
    public static final Item CRYSTAL = registerItem("repair_crystal",CrystalItem::new,rare());
    public static final List<Item> ITEMS = List.of(CORE,GEAR,HAMMER,GRAVITY,CHAIN,MINI,FIST,TESLA,
        COOLING,POWER,SPEED,PIERCE,SAW,RAIL,CRYSTAL);

    private static Item.Settings rare() { return new Item.Settings().maxCount(1).rarity(Rarity.RARE); }
    private static Item weapon(String id) { return registerItem(id,MechanicalWeapon::new,rare()); }
    private static Item module(String id) { return registerItem(id,Item::new,new Item.Settings().rarity(Rarity.UNCOMMON)); }

    public static Item installed(ItemStack stack) {
        Integer index=stack.get(ModComponents.WEAPON_MODULE);
        return index==null ? null : MODULES.get(index);
    }

    static final int PRIZE_WEIGHT=30+20+25;
    static Item prize(int roll) {
        if (roll<30) return SAW;
        if (roll<50) return RAIL;
        return CRYSTAL;
    }
    public static List<ItemStack> rewards(Random random) {
        return List.of(new ItemStack(CORE),new ItemStack(GEAR,4+random.nextInt(5)),
            new ItemStack(TITANIUM_INGOT,3+random.nextInt(2)),new ItemStack(prize(random.nextInt(PRIZE_WEIGHT))));
    }

    public record Part(Item item,int count) {
        public ItemStack stack() { return new ItemStack(item,count); }
    }
    public record Plan(Item result,List<Part> parts) {}
    private static Plan gun(Item result,Item special,int n) {
        return new Plan(result,List.of(new Part(CORE,1),new Part(GEAR,4),new Part(TITANIUM_INGOT,3),
            new Part(TITANIUM_STICK,1),new Part(Items.REDSTONE,2),new Part(special,n)));
    }
    private static Plan upgrade(Item result,Item special,int n) {
        return new Plan(result,List.of(new Part(GEAR,1),new Part(Items.COPPER_INGOT,3),
            new Part(Items.REDSTONE,2),new Part(special,n)));
    }
    public static final List<Plan> PLANS = List.of(
        gun(HAMMER,Items.IRON_BLOCK,2),gun(GRAVITY,Items.ENDER_PEARL,3),gun(CHAIN,Items.IRON_CHAIN,4),
        gun(MINI,TITANIUM_NUGGET,6),gun(FIST,Items.PISTON,2),gun(TESLA,Items.LIGHTNING_ROD,3),
        upgrade(COOLING,Items.PACKED_ICE,2),upgrade(POWER,Items.BLAZE_ROD,2),
        upgrade(SPEED,Items.REPEATER,2),upgrade(PIERCE,Items.DIAMOND,2));

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(w -> w.getPlayers().forEach(GravityThrows::tick));
    }
}
