package ru.purpir.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import ru.purpir.event.BladeDanceHandler;
import ru.purpir.event.SolarArmor;
import ru.purpir.solar.ArmorSet;

import java.util.Comparator;

public final class SolarPhantom extends PathAwareEntity {
    private static final TrackedData<Integer> OWNER = DataTracker.registerData(SolarPhantom.class, TrackedDataHandlerRegistry.INTEGER);
    private ServerPlayerEntity owner;

    @Override protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(OWNER, -1);
    }

    public int ownerId() { return dataTracker.get(OWNER); }

    public SolarPhantom(EntityType<? extends SolarPhantom> type, World world) {
        super(type, world);
        if (type == ModEntities.SOLAR_MINER) goalSelector.add(1, new MeleeAttackGoal(this, 1.15, true));
    }

    public static SolarPhantom summon(ServerPlayerEntity owner, EntityType<SolarPhantom> type) {
        ServerWorld world = owner.getEntityWorld();
        var phantom = type.create(world, SpawnReason.TRIGGERED);
        if (phantom == null) return null;
        phantom.owner = owner;
        phantom.dataTracker.set(OWNER, owner.getId());
        phantom.copyPositionAndRotation(owner);
        if (type == ModEntities.SOLAR_DOUBLE) {
            phantom.setGlowing(true);
            phantom.setAiDisabled(true);
        } else {
            // Prefer a free space beside the owner, outside the first-person camera.
            for (int side : new int[]{1, -1}) {
                double yaw = Math.toRadians(owner.getYaw());
                var offset = new net.minecraft.util.math.Vec3d(Math.cos(yaw)*side, 0, Math.sin(yaw)*side);
                var box = phantom.getBoundingBox().offset(offset);
                if (world.isSpaceEmpty(phantom, box) && !world.isSpaceEmpty(phantom, box.offset(0,-.3,0))) {
                    phantom.setPosition(owner.getEntityPos().add(offset));
                    break;
                }
            }
        }
        if (!world.spawnEntity(phantom)) return null;
        phantom.redirect(world);
        return phantom;
    }

    private void redirect(ServerWorld world) {
        boolean decoy = getType() == ModEntities.SOLAR_DOUBLE;
        if (!decoy && getTarget() != null) return;
        var mobs = world.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(12),
            mob -> mob.isAlive() && SolarArmor.hostile(mob) && BladeDanceHandler.eligible(owner, mob));
        if (decoy) {
            for (var mob : mobs) if (mob.getTarget() == owner || mob.getTarget() == null) mob.setTarget(this);
        } else {
            mobs.stream().min(Comparator.comparingDouble(e -> squaredDistanceTo(e))).ifPresent(this::setTarget);
        }
    }

    @Override public void tick() {
        if (getEntityWorld() instanceof ServerWorld world) {
            boolean decoy = getType() == ModEntities.SOLAR_DOUBLE;
            if (owner == null || !owner.isAlive() || owner.isRemoved() || owner.getEntityWorld() != world
                || age >= (decoy ? 60 : 240) || !(decoy ? ArmorSet.CHAINMAIL : ArmorSet.BRONZE).full(owner)) {
                discard();
                return;
            }
            if (getTarget() != null && (!getTarget().isAlive() || !BladeDanceHandler.eligible(owner, getTarget()))) setTarget(null);
            if (age % 5 == 0) redirect(world);
        }
        super.tick();
    }
}
