package ru.purpir.element.reactions;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.TrailParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.element.elements.FireElement;
import ru.purpir.element.elements.IceElement;

import java.util.List;

public final class SteamExplosionReaction extends Reaction {
    public static final SteamExplosionReaction INSTANCE = new SteamExplosionReaction();
    private static final AttachmentType<Long> LAST_BLAST = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "last_steam_blast"));
    private static final int WINDUP = 40;

    private SteamExplosionReaction() {
        super("steam_explosion", Text.translatable("reaction.caveborn.steam_explosion"),
            List.of(FireElement.INSTANCE, IceElement.INSTANCE));
    }

    @Override public void onActivate(Entity entity) {
        tick(entity);
    }

    @Override public void onDeactivate(Entity entity) {
        entity.removeAttached(Moonlight.COLLAPSE);
        entity.removeAttached(LAST_BLAST);
    }

    @Override public void tick(Entity entity) {
        ServerWorld world = (ServerWorld) entity.getEntityWorld();
        long now = world.getTime();
        boolean lunar = Moonlight.active(entity);
        Long last = entity.getAttached(LAST_BLAST);
        Long collapse = entity.getAttached(Moonlight.COLLAPSE);
        if (!lunar) {
            if (collapse != null) entity.removeAttached(Moonlight.COLLAPSE);
            if (last != null && now - last < 300) return;
        } else {
            // The first collapse and late upgrades both get the full two-second warning.
            if (collapse == null || last != null && collapse.equals(last)) {
                if (last != null && now - last < 200 - WINDUP) return;
                collapse = now + WINDUP;
                entity.setAttached(Moonlight.COLLAPSE, collapse);
                world.playSound(null, entity.getBlockPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.HOSTILE, .8f, 1.65f);
            }
            if (now < collapse) {
                pull(world, entity);
                return;
            }
        }
        entity.setAttached(LAST_BLAST, now);
        explode(world, entity, lunar);
    }

    private static List<LivingEntity> nearby(ServerWorld world, Entity center, int radius) {
        return world.getEntitiesByClass(LivingEntity.class, center.getBoundingBox().expand(radius),
            e -> e != center && e.isAlive() && !e.isSpectator() && e.squaredDistanceTo(center) <= radius * radius);
    }

    private static void pull(ServerWorld world, Entity center) {
        var focus = center.getBoundingBox().getCenter();
        for (var target : nearby(world, center, 6)) {
            var delta = center.getEntityPos().subtract(target.getEntityPos());
            if (delta.lengthSquared() < 1) continue;
            target.addVelocity(delta.normalize().multiply(.105));
            target.velocityModified = true;
        }
        if (world.getTime() % 3 == 0) {
            world.spawnParticles(new TrailParticleEffect(focus, 0xb690ff, 9),
                focus.x, focus.y, focus.z, 7, 2.2, 1.2, 2.2, 0);
        }
    }

    private static void explode(ServerWorld world, Entity center, boolean lunar) {
        float damage = 0;
        if (center instanceof LivingEntity living) {
            damage = living.getHealth() * (lunar ? .15f : .10f);
            if (lunar) ((ElementalReaction.PeriodicDamage) living).caveborn$periodicDamage(world, damage);
            else living.damage(world, world.getDamageSources().magic(), damage);
            living.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0));
        }

        double x = center.getX(), y = center.getY(), z = center.getZ();
        world.playSound(null, x, y, z, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.HOSTILE,
            2f, .5f + world.random.nextFloat() * .2f);
        world.spawnParticles(ParticleTypes.CLOUD, x, y + 1.4, z, lunar ? 32 : 100, 1, .84, 1, .05);
        world.spawnParticles(ParticleTypes.WHITE_SMOKE, x, y + .8, z, lunar ? 16 : 50, .5, .48, .5, .02);
        if (lunar) {
            world.playSound(null, x, y, z, SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE, SoundCategory.HOSTILE, 1f, 1.5f);
            world.spawnParticles(ParticleTypes.END_ROD, x, y + 1, z, 42, .3, .3, .3, .38);
        }
        for (var target : nearby(world, center, 4)) {
            if (lunar && damage > 0) ((ElementalReaction.PeriodicDamage) target).caveborn$periodicDamage(world, damage * .5f);
            var delta = target.getEntityPos().subtract(center.getEntityPos());
            double force = 1 - delta.length() / 4;
            var push = delta.normalize().multiply(1.5 * force);
            target.setVelocity(push.x, .4 * force, push.z);
            target.velocityModified = true;
        }
    }
}
