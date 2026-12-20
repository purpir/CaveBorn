package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import ru.purpir.Caveborn;
import ru.purpir.effect.ModStatusEffects;
import ru.purpir.util.PetMobUtil;

import java.util.SplittableRandom;

public final class BloodMoon {
    public static final Identifier ID = Identifier.of(Caveborn.MOD_ID, "blood_moon");
    public static final int HEALTH_MULTIPLIER = 5;
    private static final AttachmentType<Boolean> ACTIVE = AttachmentRegistry.create(ID,
        b -> b.syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.all()));
    private static final AttachmentType<Long> FORCED_DAY = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "forced_blood_moon_day"), b -> b.persistent(Codec.LONG));
    private static final int DAY_TICKS = 24000;
    private static final int NIGHT_START = 13000;
    private static final int CURSE_TICKS = 3 * 20;

    private BloodMoon() {}

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(BloodMoon::updateNight);
        BloodMoonBlast.register();
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof MobEntity mob && mob.getType().getSpawnGroup() == SpawnGroup.MONSTER)
                updateMob(mob, scheduled(world));
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, base, taken, blocked) -> {
            if (target instanceof PlayerEntity player && !blocked && taken > 0 && empowered(source))
                extendCurse(player, CURSE_TICKS);
        });
    }

    static void extendCurse(PlayerEntity player, int ticks) {
        var curse = ModStatusEffects.BLOOD_MOON_CURSE;
        var previous = player.getStatusEffect(curse);
        if (previous != null && previous.isInfinite()) return;
        int remaining = previous == null ? 0 : previous.getDuration();
        int duration = Math.min(remaining, Integer.MAX_VALUE - ticks) + ticks;
        player.addStatusEffect(new StatusEffectInstance(curse, duration, 0, false, false, true));
    }

    // The same night always gets the same roll, even after reloading or rewinding time.
    static boolean scheduled(long seed, long time) {
        return Math.floorMod(time, DAY_TICKS) >= NIGHT_START
            && new SplittableRandom(seed ^ Math.floorDiv(time, DAY_TICKS)).nextInt(20) == 0;
    }

    private static boolean forcedNight(long day, long time) {
        return day == Math.floorDiv(time, DAY_TICKS) && Math.floorMod(time, DAY_TICKS) >= NIGHT_START;
    }

    private static boolean scheduled(ServerWorld world) {
        if (world.getRegistryKey() != World.OVERWORLD) return false;
        long time = world.getTimeOfDay();
        Long forcedDay = world.getAttached(FORCED_DAY);
        return (forcedDay != null && forcedNight(forcedDay, time)) || scheduled(world.getSeed(), time);
    }

    public static boolean start(ServerWorld world) {
        if (active(world) && scheduled(world)) return false;
        long time = world.getTimeOfDay();
        int tick = Math.floorMod(time, DAY_TICKS);
        if (tick < NIGHT_START) {
            world.setTimeOfDay(time + NIGHT_START - tick);
            world.getServer().sendTimeUpdatePackets();
        }
        world.setAttached(FORCED_DAY, Math.floorDiv(time, DAY_TICKS));
        updateNight(world);
        return true;
    }

    public static boolean active(World world) {
        return world != null && world.hasAttached(ACTIVE);
    }

    private static void updateNight(ServerWorld world) {
        Long forcedDay = world.getAttached(FORCED_DAY);
        if (forcedDay != null && !forcedNight(forcedDay, world.getTimeOfDay())) world.removeAttached(FORCED_DAY);
        boolean night = scheduled(world);
        if (night == active(world)) return;
        if (night) world.setAttached(ACTIVE, true);
        else world.removeAttached(ACTIVE);
        for (var entity : world.iterateEntities()) {
            if (entity instanceof MobEntity mob) updateMob(mob, night);
        }
        var message = Text.translatable(night ? "message.caveborn.blood_moon.rise" : "message.caveborn.blood_moon.dawn")
            .formatted(night ? Formatting.RED : Formatting.GOLD);
        for (var player : world.getPlayers()) player.sendMessage(message, false);
    }

    public static boolean boosted(LivingEntity entity) {
        return entity.getAttributes().hasModifierForAttribute(EntityAttributes.MAX_HEALTH, ID);
    }

    private static void updateMob(MobEntity mob, boolean night) {
        if (mob.getType().getSpawnGroup() != SpawnGroup.MONSTER) return;
        boolean enable = night && PetMobUtil.getOwner(mob).isEmpty();
        if (enable == boosted(mob)) return;

        // Persist the modifier alongside Health so chunk loads never clamp boosted HP to the daytime cap.
        double fraction = (double) mob.getHealth() / mob.getMaxHealth();
        modifier(mob, EntityAttributes.MAX_HEALTH, HEALTH_MULTIPLIER - 1, enable);
        modifier(mob, EntityAttributes.MOVEMENT_SPEED, .35, enable);
        modifier(mob, EntityAttributes.FLYING_SPEED, .35, enable);
        modifier(mob, EntityAttributes.FOLLOW_RANGE, 1, enable);
        mob.setHealth((float) (fraction * mob.getMaxHealth()));
    }

    private static void modifier(MobEntity mob, RegistryEntry<EntityAttribute> attribute, double bonus, boolean enable) {
        var instance = mob.getAttributeInstance(attribute);
        if (instance == null) return;
        if (enable) instance.addPersistentModifier(new EntityAttributeModifier(ID, bonus,
            EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else instance.removeModifier(ID);
    }

    public static void tick(MobEntity mob, boolean pet) {
        if (mob.getType().getSpawnGroup() != SpawnGroup.MONSTER || !active(mob.getEntityWorld())) return;
        // Summoned pets are registered after the spawn event.
        if (pet) {
            if (boosted(mob)) updateMob(mob, false);
        } else if (mob.age % 100 == 0 && mob.isAlive() && mob.getHealth() < mob.getMaxHealth()) {
            mob.heal(1);
        }
    }

    private static boolean empowered(DamageSource source) {
        return source.getAttacker() instanceof MobEntity mob && active(mob.getEntityWorld()) && boosted(mob);
    }

    public static float damage(DamageSource source, float amount) {
        // Creepers already scale damage and reach through the explosion's power.
        if (empowered(source)) {
            if (source.getAttacker() instanceof CreeperEntity && source.isIn(DamageTypeTags.IS_EXPLOSION)) return amount;
            return amount * 2.5f;
        }
        if (source.getAttacker() instanceof PlayerEntity player && player.hasStatusEffect(ModStatusEffects.BLOOD_MOON_CURSE))
            return amount * .75f;
        return amount;
    }

    public static float healing(LivingEntity entity, float amount) {
        return entity.hasStatusEffect(ModStatusEffects.BLOOD_MOON_CURSE) ? amount * .5f : amount;
    }
}
