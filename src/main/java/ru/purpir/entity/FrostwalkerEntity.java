package ru.purpir.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LightType;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import ru.purpir.Caveborn;
import ru.purpir.effect.ModStatusEffects;

public class FrostwalkerEntity extends ZombieEntity {
    static final TagKey<Biome> SPAWN_BIOMES = TagKey.of(RegistryKeys.BIOME,
        Identifier.of(Caveborn.MOD_ID, "frostwalker_spawns"));

    public FrostwalkerEntity(EntityType<? extends FrostwalkerEntity> type, World world) {
        super(type, world);
    }

    @Override
    public boolean tryAttack(ServerWorld world, Entity target) {
        boolean hit = super.tryAttack(world, target);
        if (hit && target instanceof PlayerEntity player) {
            player.addStatusEffect(new StatusEffectInstance(ModStatusEffects.CHILL, 60), this);
        }
        return hit;
    }

    public static boolean canSpawnHere(EntityType<FrostwalkerEntity> type, ServerWorldAccess world,
                                       SpawnReason reason, BlockPos pos, Random random) {
        if (!canSpawnInDark(type, world, reason, pos, random)) return false;
        if (SpawnReason.isAnySpawner(reason)) return true;
        if (!world.getBiome(pos).isIn(SPAWN_BIOMES)) return false;

        long time = world.toServerWorld().getTimeOfDay() % 24000L;
        if (time >= 13000 && time < 23000) return true;

        int surface = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        return pos.getY() <= surface - 4 && world.getLightLevel(LightType.SKY, pos) == 0;
    }
}
