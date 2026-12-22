package ru.purpir.entity;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnLocationTypes;
import net.minecraft.entity.SpawnRestriction;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.BiomeKeys;
import ru.purpir.Caveborn;

public class ModEntities {
    public static final EntityType<FrostwalkerEntity> FROSTWALKER = register("frostwalker",
        zombieVariant(FrostwalkerEntity::new));
    public static final EntityType<AshwalkerEntity> ASHWALKER = register("ashwalker",
        zombieVariant(AshwalkerEntity::new).makeFireImmune());

    public static final EntityType<CaveFireflyEntity> CAVE_FIREFLY = register("cave_firefly",
        EntityType.Builder.create(CaveFireflyEntity::new, SpawnGroup.AMBIENT)
            .dimensions(0.25f, 0.25f)
            .maxTrackingRange(8)
            .trackingTickInterval(3));

    public static final EntityType<SolarPhantom> SOLAR_MINER = phantom("solar_miner");
    public static final EntityType<SolarPhantom> SOLAR_DOUBLE = phantom("solar_double");

    private static EntityType<SolarPhantom> phantom(String name) {
        return register(name, EntityType.Builder.<SolarPhantom>create(SolarPhantom::new, SpawnGroup.MISC)
            .dimensions(.6f, 1.95f).disableSaving().disableSummon().maxTrackingRange(8));
    }

    public static final EntityType<SolarSoulEntity> SOLAR_SOUL = register("solar_soul",
        EntityType.Builder.<SolarSoulEntity>create(SolarSoulEntity::new, SpawnGroup.MISC)
            .dimensions(0.25f, 0.25f)
            .maxTrackingRange(32)
            .trackingTickInterval(2));

    public static final EntityType<ChaosRiftEntity> CHAOS_RIFT = register("chaos_rift",
        EntityType.Builder.<ChaosRiftEntity>create(ChaosRiftEntity::new, SpawnGroup.MISC)
            .dimensions(3.0f, 3.0f)
            .maxTrackingRange(64)
            .trackingTickInterval(1));

    public static final EntityType<TumbleweedEntity> TUMBLEWEED = tumbleweed("tumbleweed");
    public static final EntityType<TumbleweedEntity> RED_TUMBLEWEED = tumbleweed("red_tumbleweed");

    private static EntityType<TumbleweedEntity> tumbleweed(String name) {
        return register(name, EntityType.Builder.<TumbleweedEntity>create(TumbleweedEntity::new, SpawnGroup.MISC)
            .dimensions(0.85f, 0.85f)
            .disableSaving()
            .maxTrackingRange(5)
            .trackingTickInterval(1));
    }

    private static <T extends ZombieEntity> EntityType.Builder<T> zombieVariant(EntityType.EntityFactory<T> factory) {
        return EntityType.Builder.create(factory, SpawnGroup.MONSTER)
            .dimensions(0.6f, 1.95f)
            .eyeHeight(1.74f)
            .passengerAttachments(2.0125f)
            .vehicleAttachment(-0.7f)
            .maxTrackingRange(8)
            .notAllowedInPeaceful();
    }

    private static <T extends net.minecraft.entity.Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        Identifier id = Identifier.of(Caveborn.MOD_ID, name);
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id);
        return Registry.register(Registries.ENTITY_TYPE, id, builder.build(key));
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(TumbleweedEntity::trySpawn);
        for (var phantom : java.util.List.of(SOLAR_MINER, SOLAR_DOUBLE)) {
            FabricDefaultAttributeRegistry.register(phantom, net.minecraft.entity.mob.MobEntity.createMobAttributes()
                .add(net.minecraft.entity.attribute.EntityAttributes.MAX_HEALTH, 20)
                .add(net.minecraft.entity.attribute.EntityAttributes.MOVEMENT_SPEED, .32)
                .add(net.minecraft.entity.attribute.EntityAttributes.ATTACK_DAMAGE, 5));
        }
        FabricDefaultAttributeRegistry.register(FROSTWALKER, FrostwalkerEntity.createZombieAttributes());
        SpawnRestriction.register(FROSTWALKER, SpawnLocationTypes.ON_GROUND,
            Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, FrostwalkerEntity::canSpawnHere);
        BiomeModifications.addSpawn(
            BiomeSelectors.tag(FrostwalkerEntity.SPAWN_BIOMES),
            SpawnGroup.MONSTER, FROSTWALKER, 25, 1, 2);

        FabricDefaultAttributeRegistry.register(ASHWALKER, ZombieEntity.createZombieAttributes());
        SpawnRestriction.register(ASHWALKER, SpawnLocationTypes.ON_GROUND,
            Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, HostileEntity::canSpawnInDark);
        BiomeModifications.addSpawn(
            BiomeSelectors.includeByKey(BiomeKeys.BASALT_DELTAS, BiomeKeys.NETHER_WASTES),
            SpawnGroup.MONSTER, ASHWALKER, 20, 1, 2);

        FabricDefaultAttributeRegistry.register(CAVE_FIREFLY, CaveFireflyEntity.createAttributes());
        SpawnRestriction.register(
            CAVE_FIREFLY,
            SpawnLocationTypes.UNRESTRICTED,
            Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,
            CaveFireflyEntity::canSpawn
        );
        BiomeModifications.addSpawn(
            BiomeSelectors.foundInOverworld(),
            SpawnGroup.AMBIENT,
            CAVE_FIREFLY,
            55,
            1,
            2
        );

        Caveborn.LOGGER.info("Registering Entities for " + Caveborn.MOD_ID);
    }
}
