package ru.purpir.entity;

import net.minecraft.entity.AreaEffectCloudEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

public class AshwalkerEntity extends ZombieEntity {
    public AshwalkerEntity(EntityType<? extends AshwalkerEntity> type, World world) {
        super(type, world);
    }

    @Override
    public boolean tryAttack(ServerWorld world, Entity target) {
        boolean hit = super.tryAttack(world, target);
        if (hit && target instanceof PlayerEntity player) {
            player.setOnFireFor(3.0f);
            leaveAshCloud(world, player);
        }
        return hit;
    }

    private void leaveAshCloud(ServerWorld world, PlayerEntity player) {
        double x = player.getX(), y = player.getBodyY(0.6), z = player.getZ();
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 12, 0.4, 0.3, 0.4, 0.02);
        var cloud = new AreaEffectCloudEntity(world, x, y, z);
        cloud.setOwner(this);
        cloud.setParticleType(ParticleTypes.ASH);
        cloud.setWaitTime(0);
        cloud.setDuration(40);
        cloud.setRadius(1.5f);
        cloud.setRadiusGrowth(-0.02f);
        world.spawnEntity(cloud);
    }
}
