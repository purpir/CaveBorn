package ru.purpir.element.reactions;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.TrailParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.element.ElementSavedData;
import ru.purpir.element.elements.MoonElement;

/** Independent of the underlying pair. Clients animate from server timestamps between events. */
public final class Moonlight {
    // Dead and unloaded entities can already be gone from the receiving client.
    static final AttachmentSyncPredicate VISIBLE_TARGET = (target, player) ->
        target instanceof LivingEntity living && living.isAlive() && living.getEntityWorld() == player.getEntityWorld();
    public static final AttachmentType<Long> SINCE = timestamp("moon_since");
    public static final AttachmentType<Long> COLLAPSE = timestamp("collapse_at");
    // Server only. A link can outlive either endpoint on the client, so send the pulse with the link.
    public static final AttachmentType<Long> WEB = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "lunar_web_pulse"));
    public static final AttachmentType<Long> FROZEN_UNTIL = timestamp("permafrost_until");
    public static final AttachmentType<Long> ROOT_UNTIL = timestamp("eclipse_until");
    private static final Identifier HEARTS = Identifier.of(Caveborn.MOD_ID, "bloom_hearts");
    private static final AttachmentType<Shield> SHIELD = AttachmentRegistry.create(HEARTS);
    private record Shield(float amount, long until) {}

    private Moonlight() {}

    // Load the synchronized attachments during mod initialization, before the first client handshake.
    static void register() {
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof LivingEntity living) clearShield(living);
        });
    }

    private static AttachmentType<Long> timestamp(String name) {
        return AttachmentRegistry.create(Identifier.of(Caveborn.MOD_ID, name),
            b -> b.syncWith(PacketCodecs.VAR_LONG, VISIBLE_TARGET));
    }

    public static boolean active(Entity entity) {
        return entity.hasAttached(SINCE);
    }

    static void update(Entity entity, boolean present, boolean newPair, Reaction reaction) {
        boolean changed = active(entity) != present;
        if (!changed && !newPair) return;
        if (!present) {
            entity.removeAttached(SINCE);
            return;
        }
        ServerWorld world = (ServerWorld) entity.getEntityWorld();
        entity.setAttached(SINCE, world.getTime());
        if (reaction == null) return;
        var center = entity.getBoundingBox().getCenter();
        world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
            SoundCategory.NEUTRAL, 1.4f, 1.35f);
        world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_HIT,
            SoundCategory.NEUTRAL, .8f, .8f);
        world.spawnParticles(ParticleTypes.END_ROD, center.x, entity.getBodyY(.95), center.z, 12, .28, .12, .28, .038);
    }

    static LivingEntity source(ServerWorld world, LivingEntity target) {
        for (var element : ElementSavedData.get(world.getServer()).getElements(target)) {
            if (element.element() == MoonElement.INSTANCE && element.source().isPresent()
                && world.getEntity(element.source().get()) instanceof LivingEntity owner && owner.isAlive()) return owner;
        }
        return null;
    }

    static void drain(ServerWorld world, LivingEntity target, float lost) {
        if (lost <= 0) return;
        var owner = source(world, target);
        if (owner == null || owner == target) return;
        owner.heal(lost * .30f);
        var start = target.getBoundingBox().getCenter();
        var end = owner.getBoundingBox().getCenter();
        for (int i = 0; i < 3; i++) {
            world.spawnParticles(new TrailParticleEffect(end, i == 1 ? 0xf6faff : 0xb47cff, 12 + i * 3),
                start.x, start.y, start.z, 2, .22, .45, .22, 0);
        }
    }

    static void overheal(LivingEntity entity, float extra) {
        if (extra <= 0 || !entity.isAlive()) return;
        var max = entity.getAttributeInstance(EntityAttributes.MAX_ABSORPTION);
        if (max == null) return;
        Shield shield = entity.getAttached(SHIELD);
        float previous = shield == null ? 0 : shield.amount;
        float amount = Math.min(10, previous + extra);
        max.removeModifier(HEARTS);
        max.addTemporaryModifier(new EntityAttributeModifier(HEARTS, amount, EntityAttributeModifier.Operation.ADD_VALUE));
        entity.setAbsorptionAmount(entity.getAbsorptionAmount() + amount - previous);
        entity.setAttached(SHIELD, new Shield(amount, entity.getEntityWorld().getTime() + 300));
    }

    // Only the remaining bloom hearts expire. Other sources of absorption keep their own duration.
    public static void absorptionChanging(LivingEntity entity, float next) {
        Shield shield = entity.getAttached(SHIELD);
        if (shield == null || next >= entity.getAbsorptionAmount()) return;
        float left = Math.max(0, shield.amount - (entity.getAbsorptionAmount() - next));
        entity.setAttached(SHIELD, new Shield(left, shield.until));
    }

    public static void tickShield(LivingEntity entity) {
        Shield shield = entity.getAttached(SHIELD);
        if (shield != null && (shield.amount <= 0 || entity.getEntityWorld().getTime() >= shield.until)) {
            clearShield(entity);
        }
    }

    private static void clearShield(LivingEntity entity) {
        Shield shield = entity.getAttached(SHIELD);
        if (shield == null) return;
        entity.removeAttached(SHIELD);
        var max = entity.getAttributeInstance(EntityAttributes.MAX_ABSORPTION);
        if (max != null) max.removeModifier(HEARTS);
        entity.setAbsorptionAmount(Math.max(0, entity.getAbsorptionAmount() - shield.amount));
    }

    public static boolean rooted(LivingEntity entity) {
        return entity.getAttachedOrElse(ROOT_UNTIL, 0L) > entity.getEntityWorld().getTime();
    }
}
