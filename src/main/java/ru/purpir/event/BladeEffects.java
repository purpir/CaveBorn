package ru.purpir.event;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.Caveborn;
import ru.purpir.network.ModPackets.TitaniumArcPayload;
import ru.purpir.solar.BladeDance;
import ru.purpir.solar.BladeDance.Blade;

import java.util.ArrayList;
import java.util.Comparator;

public final class BladeEffects {
    static final AttachmentType<Long> STUN_UNTIL = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "blade_stun"), b -> b.syncWith(PacketCodecs.VAR_LONG, AttachmentSyncPredicate.all()));
    private static final AttachmentType<Long> ROOT_UNTIL = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "blade_root"), b -> b.syncWith(PacketCodecs.VAR_LONG, AttachmentSyncPredicate.all()));

    private BladeEffects() {}

    public static boolean stunned(LivingEntity entity) {
        Long until = entity.getAttached(STUN_UNTIL);
        return until != null && until > entity.getEntityWorld().getTime();
    }

    public static boolean rooted(LivingEntity entity) {
        Long until = entity.getAttached(ROOT_UNTIL);
        return until != null && until > entity.getEntityWorld().getTime();
    }

    // Echoes must pass the original swing's hurt cooldown, without clearing it for other attackers.
    public static final class BladeDamage extends DamageSource {
        private final Blade blade;
        private final Vec3d origin;

        BladeDamage(ServerPlayerEntity player, Blade blade, Vec3d origin) {
            super(player.getDamageSources().playerAttack(player).getTypeRegistryEntry(), player);
            this.blade = blade;
            this.origin = origin;
        }

        @Override public boolean isIn(TagKey<DamageType> tag) {
            return tag.equals(DamageTypeTags.BYPASSES_COOLDOWN) || super.isIn(tag);
        }

        @Override public Vec3d getPosition() { return origin; }
        public boolean piercesArmor() { return blade == Blade.IRON; }
    }

    static void strike(ServerWorld world, ServerPlayerEntity player, LivingEntity target, Blade blade, float damage) {
        Vec3d center = target.getBoundingBox().getCenter();
        Vec3d origin = player.getEntityPos();
        if (blade == Blade.BRONZE) {
            origin = BladeDance.behind(center, target.getBodyYaw());
            world.spawnParticles(ParticleTypes.REVERSE_PORTAL, origin.x, origin.y, origin.z, 12, 0.18, 0.3, 0.18, 0.04);
        }
        if (!target.damage(world, new BladeDamage(player, blade, origin), damage)) return;
        EventHorizon.shareHit(player, target, damage);
        world.spawnParticles(ParticleTypes.CRIT, center.x, center.y, center.z, 4, 0.18, 0.22, 0.18, 0.1);
        switch (blade) {
            case WOOD -> {
                target.setVelocity(target.getVelocity().add(0, 0.55, 0));
                target.velocityModified = true;
            }
            case STONE -> {
                target.setAttached(STUN_UNTIL, world.getTime() + 10);
                target.stopUsingItem();
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 10, 9), player);
            }
            case COPPER -> {
                world.spawnParticles(ParticleTypes.GUST, center.x, center.y, center.z, 1, 0, 0, 0, 0);
                for (LivingEntity nearby : world.getEntitiesByClass(LivingEntity.class, target.getBoundingBox().expand(3),
                        e -> e.isAlive() && (e == target || BladeDanceHandler.hostile(player, e)
                            && BladeDanceHandler.eligible(player, e) && e.squaredDistanceTo(target) <= 9 && target.canSee(e)))) {
                    Vec3d from = nearby == target ? player.getEntityPos() : target.getEntityPos();
                    nearby.addVelocity(nearby.getEntityPos().subtract(from).normalize().multiply(0.65).add(0, 0.18, 0));
                    nearby.velocityModified = true;
                }
            }
            case GOLD -> {
                player.heal(1);
                world.spawnParticles(ParticleTypes.HEART, player.getX(), player.getBodyY(0.9), player.getZ(),
                    1, 0.25, 0.15, 0.25, 0);
            }
            case DIAMOND -> {
                target.setAttached(ROOT_UNTIL, world.getTime() + 20);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20, 9), player);
            }
            case NETHERITE -> target.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 60, 1), player);
            case VACUUMITE -> VacuumiteSwordHandler.mark(world, player, target);
            case TITANIUM -> chainLightning(world, player, target);
            case IRON, BRONZE -> { } // Handled by the damage source.
        }
    }

    private static void chainLightning(ServerWorld world, ServerPlayerEntity player, LivingEntity first) {
        var hit = new ArrayList<LivingEntity>(3);
        hit.add(first);
        LivingEntity current = first;
        world.playSound(null, first.getBlockPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 0.45f, 1.8f);
        for (int jump = 0; jump < 2; jump++) {
            LivingEntity from = current;
            current = world.getEntitiesByClass(LivingEntity.class, from.getBoundingBox().expand(5),
                e -> e.isAlive() && !hit.contains(e) && BladeDanceHandler.hostile(player, e)
                    && BladeDanceHandler.eligible(player, e) && e.squaredDistanceTo(from) <= 25 && from.canSee(e))
                .stream().min(Comparator.comparingDouble(from::squaredDistanceTo)).orElse(null);
            if (current == null) break;
            hit.add(current);
            current.damage(world, new BladeDamage(player, Blade.TITANIUM, from.getBoundingBox().getCenter()), 3);
        }
        if (hit.size() < 2) return;
        var packet = new TitaniumArcPayload(hit.stream().map(LivingEntity::getId).toList());
        for (var viewer : PlayerLookup.around(world, first.getEntityPos(), 48)) {
            if (ServerPlayNetworking.canSend(viewer, TitaniumArcPayload.ID)) ServerPlayNetworking.send(viewer, packet);
        }
    }
}
