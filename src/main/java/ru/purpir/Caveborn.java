package ru.purpir;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.MapleBlocks;
import ru.purpir.block.entity.ModBlockEntities;
import ru.purpir.block.entity.AutoSpawnerSavedData;
import ru.purpir.command.CavebornCommand;
import ru.purpir.command.LocateFeatureCommand;
import ru.purpir.element.ElementCommand;
import ru.purpir.element.ElementTickHandler;
import ru.purpir.element.ModElements;
import ru.purpir.element.reactions.ModReactions;
import ru.purpir.element.reactions.ReactionManager;
import ru.purpir.entity.ModEntities;
import ru.purpir.item.ModArmorMaterials;
import ru.purpir.item.ModItems;
import ru.purpir.ability.MaceAbility;
import ru.purpir.ability.WindChargeAbility;
import ru.purpir.screen.ModScreenHandlers;
import ru.purpir.world.ModFeatures;
import ru.purpir.world.ModOreGeneration;

public class Caveborn implements ModInitializer {
    public static final String MOD_ID = "caveborn";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        // Загружаем конфигурацию
        ru.purpir.config.SolarAbilityConfig.getInstance();
        
        // Регистрируем элементы
        ModElements.register();

        // Регистрируем реакции
        ru.purpir.event.ElementalSword.register();
        ModReactions.register();

        // Регистрируем команды
        LocateFeatureCommand.initialize();
        ru.purpir.world.Wind.initialize();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            CavebornCommand.register(dispatcher);
            LocateFeatureCommand.register(dispatcher);
            ElementCommand.register(dispatcher);
        });
        
        ModArmorMaterials.initialize();
        ru.purpir.component.ModComponents.register();
        ModBlocks.registerModBlocks();
        MapleBlocks.register();
        ru.purpir.effect.ModStatusEffects.register();
        ru.purpir.event.BloodMoon.register();
        ModBlockEntities.register();
        AutoSpawnerSavedData.register();
        ModEntities.register();
        ModItems.registerModItems();
        ru.purpir.engineering.Engineering.register();
        ru.purpir.item.MinersChalkItem.register();
        ru.purpir.world.ElementLoot.register();
        ru.purpir.city.MinersCity.register();
        ru.purpir.factory.AbandonedFactory.register();
        ModScreenHandlers.register();
        ru.purpir.network.ModPackets.registerServer();
        ru.purpir.minecart.MinecartTransportHandler.register();
        ModFeatures.register();
        ModOreGeneration.generateOres();
        ru.purpir.enchantment.ModEnchantments.register();
        ru.purpir.event.MultiblockEvents.register();
        ru.purpir.event.SolarCrystalTransformationHandler.register();
        ru.purpir.event.BladeDanceHandler.register();
        ru.purpir.event.SolarDamageHandler.register();
        ru.purpir.event.SolarTridentHandler.register();
        ru.purpir.event.SolarStrikeHandler.register();
        MaceAbility.registerTicker();
        WindChargeAbility.register();
        ru.purpir.event.SolarShieldHandler.register();
        ru.purpir.event.SolarCrystalDustHandler.register();
        ru.purpir.event.SolarTotemHandler.register();
        ru.purpir.event.TimeStop.register();
        ru.purpir.event.SolarHornAbility.register();
        ru.purpir.event.SolarArsenal.register();
        ru.purpir.event.SolarRustedMinerKeyHandler.register();
        ru.purpir.event.SolarBronzeAxeHandler.register();
        ru.purpir.event.ZincKnifeHandler.register();
        ru.purpir.event.SolarZincKnifeHandler.register();
        ru.purpir.bestiary.Bestiary.register();
        ru.purpir.event.PetMobTickHandler.register();
        ru.purpir.event.VeinMinerHandler.register();
        ru.purpir.event.VacuumiteMagnetHandler.register();
        ru.purpir.event.VacuumiteSwordHandler.register();
        ru.purpir.eventaltar.EventAltarHandler.register();
        ru.purpir.item.CrackHammerItem.registerTicker();
        ReactionManager.registerEvents();
        ElementTickHandler.register();
        
        ru.purpir.solar.SolarPointBank.register();
        ru.purpir.event.SolarArmor.register();
        ru.purpir.util.WallManager.register();
        
        LOGGER.info("Caveborn mod initialized!");
    }
}
