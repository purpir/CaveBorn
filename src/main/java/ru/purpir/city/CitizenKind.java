package ru.purpir.city;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import java.util.Locale;

public enum CitizenKind {
    LOST_MINER(35, 5, .26, .65f, 1.95f, 1),
    POWDER_MINER(25, 4, .24, .65f, 1.95f, 1),
    CAVE_STALKER(40, 7, .35, .58f, 2.45f, 1),
    RUST_AUTOMATON(80, 9, .20, 1.05f, 2.45f, 1.24f),
    BLIGHTED_MINER(45, 6, .25, .65f, 1.95f, 1),
    GEAR_SPIDER(20, 4, .34, 1.3f, .8f, 1),
    WAREHOUSE_WARDEN(250, 12, .23, 1.4f, 3.2f, 1.6f),
    MAD_ENGINEER(350, 10, .29, .9f, 2.48f, 1.23f),
    DEEP_BORER(450, 15, .24, 2.6f, 2.2f, 1.55f),
    MINER_KING(1000, 17, .24, 1.8f, 3.9f, 1.85f),
    MINER_RESIDENT(40, 0, .22, .6f, 1.95f, 1),
    CITY_TRADER(40, 0, .22, .6f, 1.95f, 1),
    CITY_SMITH(55, 0, .22, .6f, 1.95f, 1),
    CITY_ENGINEER(45, 0, .22, .6f, 1.95f, 1);

    public final String id = name().toLowerCase(Locale.ROOT);
    public final int hp, damage;
    public final double speed;
    public final float width, height, scale;
    public EntityType<CityMob> type;
    public SpawnEggItem spawnEgg;

    CitizenKind(int hp, int damage, double speed, float width, float height, float scale) {
        this.hp=hp;
        this.damage=damage;
        this.speed=speed;
        this.width=width;
        this.height=height;
        this.scale=scale;
    }

    public boolean boss() { return hp >= 250; }
    public boolean friendly() { return damage == 0; }

    public static void register() {
        for (CitizenKind k : values()) {
            var key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of("caveborn", k.id));
            k.type = Registry.register(Registries.ENTITY_TYPE, key,
                EntityType.Builder.<CityMob>create((t,w) -> new CityMob(t,w,k),
                    k.friendly() ? SpawnGroup.CREATURE : SpawnGroup.MONSTER)
                .dimensions(k.width,k.height).maxTrackingRange(10).build(key));
            FabricDefaultAttributeRegistry.register(k.type, MobEntity.createMobAttributes()
                .add(EntityAttributes.MAX_HEALTH, k.hp)
                .add(EntityAttributes.MOVEMENT_SPEED, k.speed)
                .add(EntityAttributes.ATTACK_DAMAGE, k.damage)
                .add(EntityAttributes.ARMOR, k == WAREHOUSE_WARDEN ? 15 : k == RUST_AUTOMATON ? 10 : k.boss() ? 5 : 1)
                .add(EntityAttributes.KNOCKBACK_RESISTANCE,k.boss() ? .85 : .08)
                .add(EntityAttributes.FOLLOW_RANGE, 32));
            var eggKey=RegistryKey.of(RegistryKeys.ITEM, Identifier.of("caveborn",k.id+"_spawn_egg"));
            k.spawnEgg=Registry.register(Registries.ITEM,eggKey,
                new SpawnEggItem(new Item.Settings().registryKey(eggKey).spawnEgg(k.type)));
        }
    }

    public CityMob spawn(ServerWorld world, BlockPos pos) {
        return spawn(world,pos,true);
    }

    CityMob spawn(ServerWorld world, BlockPos pos, boolean citySpawn) {
        CityMob mob=type.create(world, SpawnReason.STRUCTURE);
        if (mob == null) return null;
        mob.refreshPositionAfterTeleport(pos.toBottomCenterPos());
        mob.home=pos.toImmutable();
        mob.citySpawn=citySpawn;
        mob.setPersistent();
        return world.spawnEntity(mob) ? mob : null;
    }
}
