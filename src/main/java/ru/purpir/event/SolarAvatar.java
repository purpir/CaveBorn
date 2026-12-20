package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Box;
import java.util.List;
import ru.purpir.effect.ModStatusEffects;
import ru.purpir.element.reactions.ElementalReaction;
import ru.purpir.entity.SolarPhantom;

import static ru.purpir.solar.ArmorSet.NETHERITE_TITANIUM;

public final class SolarAvatar {
    public static final int DURATION = 15 * 20;
    public static final int COOLDOWN = 90 * 20;
    public static final AttachmentType<Integer> RAGE = AttachmentRegistry.create(
        Identifier.of("caveborn", "solar_rage"), b -> b.syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
    public static final AttachmentType<Long> UNTIL = AttachmentRegistry.create(
        Identifier.of("caveborn", "avatar_until"), b -> b.syncWith(PacketCodecs.VAR_LONG, AttachmentSyncPredicate.all()));
    public static final AttachmentType<Long> READY = AttachmentRegistry.create(
        Identifier.of("caveborn", "avatar_ready"), b -> b.persistent(Codec.LONG).copyOnDeath()
            .syncWith(PacketCodecs.VAR_LONG, AttachmentSyncPredicate.targetOnly()));
    private static final AttachmentType<Integer> COMBO = AttachmentRegistry.create(Identifier.of("caveborn", "avatar_combo"));

    private SolarAvatar() {}

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (var player : world.getPlayers()) tick(world, player);
        });
    }

    private static void bonuses(PlayerEntity player, int count, boolean active) {
        SolarArmor.bonus(player, EntityAttributes.ATTACK_DAMAGE, active ? .35 : count >= 2 ? .12 : count == 1 ? .05 : 0);
        SolarArmor.bonus(player, EntityAttributes.ATTACK_SPEED, active ? .25 : count >= 2 ? .10 : 0);
    }

    private static void tick(ServerWorld world, ServerPlayerEntity player) {
        int count = player.isAlive() ? NETHERITE_TITANIUM.count(player) : 0;
        long now = world.getTime();
        boolean active = count == 4 && now < player.getAttachedOrElse(UNTIL, 0L);
        bonuses(player, count, active);
        if (count < 4 && player.hasAttached(RAGE)) player.removeAttached(RAGE);
        if (!active) {
            if (player.hasAttached(UNTIL)) {
                player.removeAttached(UNTIL);
                player.removeAttached(COMBO);
            }
            return;
        }

        world.spawnParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + .25, player.getZ(), 3, .2, .2, .2, .03);
        if (now % 10 == 0) {
            for (var enemy : enemies(player, player.getEntityPos(), 4, null)) {
                enemy.addStatusEffect(new StatusEffectInstance(ModStatusEffects.SOLAR_BURN, 30, 0), player);
            }
        }
    }

    static void hit(ServerPlayerEntity player, LivingEntity target) {
        ServerWorld world = player.getEntityWorld();
        long now = world.getTime();
        if (now < player.getAttachedOrElse(UNTIL, 0L)) {
            int hits = (player.getAttachedOrElse(COMBO, 0) + 1) % 3;
            player.setAttached(COMBO, hits);
            if (hits == 0) blast(player, target);
            return;
        }
        if (now < player.getAttachedOrElse(READY, 0L)) return;
        int rage = player.getAttachedOrElse(RAGE, 0) + 10;
        if (rage < 100) {
            player.setAttached(RAGE, rage);
            return;
        }
        player.removeAttached(RAGE);
        player.setAttached(UNTIL, now + DURATION);
        player.setAttached(READY, now + DURATION + COOLDOWN);
        bonuses(player, 4, true);
        ru.purpir.solar.ArmorFeedback.Trigger.AVATAR.send(player);
        player.sendMessage(Text.translatable(NETHERITE_TITANIUM.key + ".4").formatted(Formatting.GOLD), true);
        world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY()+1, player.getZ(), 60, .6, .9, .6, .2);
        world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1, 1.4f);
    }

    private static List<LivingEntity> enemies(ServerPlayerEntity player, Vec3d center, double radius, LivingEntity primary) {
        return player.getEntityWorld().getEntitiesByClass(LivingEntity.class, new Box(center, center).expand(radius),
            e -> e.isAlive() && !(e instanceof SolarPhantom) && e.squaredDistanceTo(center) <= radius * radius
                && (e == primary || SolarArmor.hostile(e) || BladeDanceHandler.hostile(player, e) || e instanceof PlayerEntity)
                && BladeDanceHandler.eligible(player, e));
    }

    private static void blast(ServerPlayerEntity player, LivingEntity target) {
        ServerWorld world = player.getEntityWorld();
        Vec3d center = target.getEntityPos();
        ru.purpir.solar.ArmorFeedback.Trigger.BLAST.send(player, player.getEntityPos(), center);
        world.spawnParticles(ParticleTypes.EXPLOSION, center.x, center.y + .8, center.z, 1, 0, 0, 0, 0);
        world.spawnParticles(ParticleTypes.FLAME, center.x, center.y + .8, center.z, 32, .4, .3, .4, .14);
        world.playSound(null, target.getBlockPos(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, .45f, 1.6f);
        for (var enemy : enemies(player, center, 3, target)) {
            ((ElementalReaction.PeriodicDamage)enemy).caveborn$spellDamage(world, world.getDamageSources().indirectMagic(player, player), 6);
        }
    }
}
