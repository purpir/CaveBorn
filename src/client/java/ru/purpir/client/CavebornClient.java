package ru.purpir.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import ru.purpir.block.MapleBlocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraft.client.render.item.tint.TintSourceTypes;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.entity.ModBlockEntities;
import ru.purpir.city.CityGate;
import ru.purpir.client.render.CityGateRenderer;
import ru.purpir.client.render.EnrichmentTableRenderer;
import ru.purpir.client.render.HudPart;
import ru.purpir.client.render.ElementalHud;
import ru.purpir.client.render.BladeDanceRenderer;
import ru.purpir.client.render.EventHorizonRenderer;
import ru.purpir.client.render.BlockTintSource;
import ru.purpir.client.render.ChaosRiftEntityRenderer;
import ru.purpir.client.render.TumbleweedRenderer;
import ru.purpir.client.render.Sandstorm;
import ru.purpir.client.render.FireflyParticles;
import ru.purpir.client.render.ZombieVariantRenderer;
import ru.purpir.client.render.AutomaticSpawnerBlockEntityRenderer;
import ru.purpir.client.render.MinecartSpeedHud;
import ru.purpir.client.render.MinecartChainRenderer;
import ru.purpir.client.render.RootBindingChainRenderer;
import ru.purpir.client.render.LaserTransmitterRenderer;
import ru.purpir.client.render.SolarBurnOverlay;
import ru.purpir.client.render.SolarPointsHud;
import ru.purpir.client.render.TitaniumArcRenderer;
import ru.purpir.client.screen.BagScreen;
import ru.purpir.client.screen.BestiaryScreen;
import ru.purpir.client.screen.CityMapScreen;
import ru.purpir.client.screen.CrusherScreen;
import ru.purpir.client.screen.EnrichmentScreen;
import ru.purpir.client.screen.AutoSpawnerScreen;
import ru.purpir.client.screen.AutoSpawnerStorageScreen;
import ru.purpir.client.screen.EventAltarScreen;
import ru.purpir.client.screen.SolarInfusionGuideScreen;
import ru.purpir.entity.ModEntities;
import ru.purpir.item.ModItems;
import ru.purpir.network.ModPackets;
import ru.purpir.minecart.MinecartTransportHandler;
import ru.purpir.screen.ModScreenHandlers;

public class CavebornClient implements ClientModInitializer {
    private static final int BRONZE_AXE_DOUBLE_JUMP_MIN_AIR_TICKS = 3;

    private boolean caveborn$bronzeAxeAirJumpUsed;
    private boolean caveborn$jumpWasDown;
    private boolean hpLog;
    private int caveborn$bronzeAxeAirTicks;

    @Override
    public void onInitializeClient() {
        BestiaryScreen.register();
        ru.purpir.client.screen.ChalkScreen.register();
        ru.purpir.client.render.ChalkRenderer.register();
        ru.purpir.client.city.CityRenderer.register();
        ru.purpir.client.city.MachineRenderer.register();
        ru.purpir.client.render.engineering.WeaponRenderer.register();
        ru.purpir.client.render.engineering.WeaponEffects.register();
        // Регистрируем свой TintSource для блоков
        TintSourceTypes.ID_MAPPER.put(
            Identifier.of(Caveborn.MOD_ID, "block"),
            BlockTintSource.CODEC
        );
        
        // Инициализация динамических текстур
        TextureInitializer.initialize();
        
        // Регистрируем тултип для солнечной инфузии
        SolarInfusionTooltip.register();
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (stack.getItem() instanceof ru.purpir.engineering.MechanicalWeapon) {
                var module=ru.purpir.engineering.Engineering.installed(stack);
                lines.add(net.minecraft.text.Text.translatable("engineering.caveborn.socket",
                    module==null ? net.minecraft.text.Text.translatable("engineering.caveborn.empty") : module.getName())
                    .formatted(net.minecraft.util.Formatting.AQUA));
            }
            if (ru.purpir.city.CityGear.isCityItem(stack)) {
                lines.add(net.minecraft.text.Text.translatable(stack.getItem().getTranslationKey()+".tip")
                    .formatted(net.minecraft.util.Formatting.AQUA));
            }
        });
        HudPart.load();
        SolarPointsHud.register();
        ElementalHud.register();
        ru.purpir.client.render.ElementalModel.register();
        ru.purpir.client.render.ElementalEffects.register();
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.HpLogPayload.ID,
            (payload, context) -> hpLog = payload.enabled());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            hpLog = false;
            SolarPointsClientState.setPoints(0);
        });
        HudRenderCallback.EVENT.register((draw, ticks) -> {
            if (!hpLog) return;
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.options.hudHidden || client.player == null || !client.player.hasPermissionLevel(2)
                || !(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target) || !target.isAlive()) return;
            String hp = "♥ " + Math.round(target.getHealth() * 10) / 10f + " / " + Math.round(target.getMaxHealth() * 10) / 10f;
            ElementalHud.health(draw, hp);
            ElementalHud.timers(draw, target);
        });
        BladeDanceRenderer.register();
        ru.purpir.client.render.SolarWings.register();
        ru.purpir.client.render.ArmorHud.register();
        ru.purpir.client.render.ArmorEffects.register();
        TitaniumArcRenderer.register();
        ru.purpir.client.render.MinerKeyRenderer.register();
        ru.purpir.client.render.SolarCastRenderer.register();
        ru.purpir.client.render.AltarRewardRenderer.register();
        EventHorizonRenderer.register();
        SolarBurnOverlay.register();
        ru.purpir.client.render.BloodMoonRenderer.register();
        if (MinecartTransportHandler.ENABLED) {
            MinecartSpeedHud.register();
        }
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.SolarPointsPayload.ID,
            (payload, context) -> SolarPointsClientState.setPoints(payload.points()));
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenCityMapPayload.ID,
            (payload, context) -> context.client().setScreen(new CityMapScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.OpenAltarScreenPayload.ID,
            (payload, context) -> context.client().setScreen(new EventAltarScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.AltarScenePayload.ID,
            (payload, context) -> {
                if (context.client().currentScreen instanceof EventAltarScreen) context.client().setScreen(null);
            });
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.RootBindingChainsPayload.ID,
            (payload, context) -> RootBindingClientState.setLinks(payload.entityLinks()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> RootBindingClientState.clear());
        if (MinecartTransportHandler.ENABLED) {
            ClientPlayNetworking.registerGlobalReceiver(ModPackets.MinecartChainsPayload.ID,
                (payload, context) -> MinecartChainClientState.setLinks(payload.entityLinks()));
        }
        
        // Регистрируем экран сумки
        HandledScreens.register(ModScreenHandlers.BAG_SCREEN_HANDLER, BagScreen::new);
        HandledScreens.register(ru.purpir.engineering.Engineering.BENCH, ru.purpir.client.screen.BenchScreen::new);
        HandledScreens.register(ModScreenHandlers.CRUSHER_SCREEN_HANDLER, CrusherScreen::new);
        HandledScreens.register(ModScreenHandlers.ENRICHMENT_TABLE, EnrichmentScreen::new);
        HandledScreens.register(ModScreenHandlers.AUTO_SPAWNER_SCREEN_HANDLER, AutoSpawnerScreen::new);
        HandledScreens.register(ModScreenHandlers.AUTO_SPAWNER_STORAGE_SCREEN_HANDLER, AutoSpawnerStorageScreen::new);
        EntityRendererRegistry.register(ModEntities.CAVE_FIREFLY, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.FROSTWALKER, ctx -> new ZombieVariantRenderer(ctx, "frostwalker"));
        EntityRendererRegistry.register(ModEntities.ASHWALKER, ctx -> new ZombieVariantRenderer(ctx, "ashwalker"));
        FireflyParticles.register();
        EntityRendererRegistry.register(ModEntities.SOLAR_SOUL, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.CHAOS_RIFT, ChaosRiftEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.TUMBLEWEED, TumbleweedRenderer::new);
        EntityRendererRegistry.register(ModEntities.RED_TUMBLEWEED, TumbleweedRenderer::new);
        BlockEntityRendererFactories.register(ModBlockEntities.AUTOMATIC_SPAWNER, AutomaticSpawnerBlockEntityRenderer::new);
        BlockEntityRendererFactories.register(CityGate.motorType, CityGateRenderer::new);
        BlockEntityRendererFactories.register(ModBlockEntities.ENRICHMENT_TABLE, EnrichmentTableRenderer::new);
        RootBindingChainRenderer.register();
        LaserTransmitterRenderer.register();
        if (MinecartTransportHandler.ENABLED) {
            MinecartChainRenderer.register();
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tickClientSystems);

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClient()) {
                return ActionResult.PASS;
            }

            if (player.getStackInHand(hand).isOf(ModItems.BESTIARY)) {
                MinecraftClient.getInstance().setScreen(new BestiaryScreen());
                return ActionResult.SUCCESS;
            }
            if (player.getStackInHand(hand).isOf(ModItems.SOLAR_INFUSION_GUIDE)) {
                MinecraftClient.getInstance().setScreen(new SolarInfusionGuideScreen());
                return ActionResult.SUCCESS;
            }

            return ActionResult.PASS;
        });
        
        // Регистрируем прозрачный рендер для сорняков
        BlockRenderLayerMap.putBlock(ModBlocks.WEED, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.WEED_TOP, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.HOGWEED, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.HOGWEED_PASTE, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.SOLAR_IRIS, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.VOID_EYE_PLANT, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.VOID_LANTERN, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.CRYSTAL_GROWTH, BlockRenderLayer.CUTOUT);
        BlockRenderLayerMap.putBlock(ModBlocks.AUTOMATIC_SPAWNER, BlockRenderLayer.CUTOUT);
        
        // Прозрачность для титановых блоков
        for (var metal : ModBlocks.METALS) {
            BlockRenderLayerMap.putBlock(metal.grate(), BlockRenderLayer.CUTOUT);
            BlockRenderLayerMap.putBlock(metal.bars(), BlockRenderLayer.CUTOUT);
            BlockRenderLayerMap.putBlock(metal.door(), BlockRenderLayer.CUTOUT);
            BlockRenderLayerMap.putBlock(metal.trapdoor(), BlockRenderLayer.CUTOUT);
        }
        MapleBlocks.PLANTS.forEach(block -> BlockRenderLayerMap.putBlock(block, BlockRenderLayer.CUTOUT));
        BlockRenderLayerMap.putBlocks(BlockRenderLayer.CUTOUT, MapleBlocks.DOOR, MapleBlocks.TRAPDOOR,
            MapleBlocks.POTTED_SAPLING, MapleBlocks.POTTED_FERN, MapleBlocks.POTTED_GOLDENROD);
        ColorProviderRegistry.BLOCK.register((state, world, pos, tint) -> 0xFFFF862C, MapleBlocks.LEAVES);
        ColorProviderRegistry.BLOCK.register((state, world, pos, tint) -> 0xFFEB4430, MapleBlocks.RED_LEAVES);
        ColorProviderRegistry.BLOCK.register((state, world, pos, tint) -> 0xFFFFCC42, MapleBlocks.GOLDEN_LEAVES);
    }

    private void tickBronzeAxeDoubleJump(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            caveborn$bronzeAxeAirJumpUsed = false;
            caveborn$jumpWasDown = false;
            caveborn$bronzeAxeAirTicks = 0;
            return;
        }

        boolean jumpDown = client.options.jumpKey.isPressed();
        if (client.player.isOnGround()) {
            caveborn$bronzeAxeAirJumpUsed = false;
            caveborn$jumpWasDown = jumpDown;
            caveborn$bronzeAxeAirTicks = 0;
            return;
        }

        if (jumpDown) ru.purpir.event.SolarArmor.glide(client.player);
        caveborn$bronzeAxeAirTicks++;
        if (caveborn$bronzeAxeAirTicks >= BRONZE_AXE_DOUBLE_JUMP_MIN_AIR_TICKS &&
            jumpDown && !caveborn$jumpWasDown && !caveborn$bronzeAxeAirJumpUsed &&
            (isHoldingInfusedBronzeAxe(client) || ru.purpir.solar.ArmorSet.LEATHER.full(client.player))) {
            caveborn$bronzeAxeAirJumpUsed = true;
            ClientPlayNetworking.send(new ModPackets.BronzeAxeDoubleJumpPayload());
        }
        caveborn$jumpWasDown = jumpDown;
    }

    private void tickClientSystems(MinecraftClient client) {
        Sandstorm.tick(client);
        tickBronzeAxeDoubleJump(client);
        tickMinecartControls(client);
    }

    private void tickMinecartControls(MinecraftClient client) {
        if (!MinecartTransportHandler.ENABLED) {
            return;
        }

        if (client.player == null || !(client.player.getVehicle() instanceof net.minecraft.entity.vehicle.AbstractMinecartEntity)) {
            return;
        }

        ClientPlayNetworking.send(new ModPackets.MinecartControlPayload(
            client.options.forwardKey.isPressed(),
            client.options.backKey.isPressed()
        ));
    }

    private boolean isHoldingInfusedBronzeAxe(MinecraftClient client) {
        return isInfusedBronzeAxe(client.player.getMainHandStack()) || isInfusedBronzeAxe(client.player.getOffHandStack());
    }

    private boolean isInfusedBronzeAxe(net.minecraft.item.ItemStack stack) {
        return stack.isOf(ModItems.BRONZE_AXE) && ru.purpir.enchantment.SolarInfusionSystem.isInfused(stack);
    }
}
