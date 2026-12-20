package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.city.CityMob;
import ru.purpir.entity.ModEntities;
import ru.purpir.entity.SolarPhantom;
import ru.purpir.solar.ArmorSet;
import ru.purpir.solar.ArmorFeedback;
import ru.purpir.solar.ArmorFeedback.Trigger;
import ru.purpir.solar.ArmorFeedback.Gauges;
import ru.purpir.solar.SolarPointBank;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static ru.purpir.solar.ArmorSet.*;

public final class SolarArmor {
    private static final Identifier BONUS = Identifier.of("caveborn", "solar_armor");
    private static final AttachmentType<State> STATE = AttachmentRegistry.create(BONUS);
    private static final AttachmentType<Long> DISCHARGE = timer("discharge");
    private static final AttachmentType<Long> DECOY = timer("decoy");
    private static final AttachmentType<Long> BASTION = timer("bastion");
    private static final AttachmentType<Long> ZENITH = timer("zenith");
    private static final AttachmentType<Long> ORBIT = timer("orbit");
    private static final AttachmentType<Long> REBIRTH = timer("rebirth");
    public static final AttachmentType<Integer> SHARDS = AttachmentRegistry.create(
        Identifier.of("caveborn", "orbit_shards"), b -> b.syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    public static final AttachmentType<Boolean> AIR_JUMP = AttachmentRegistry.create(
        Identifier.of("caveborn", "leather_jump"), b -> b.syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.targetOnly()));

    private static AttachmentType<Long> timer(String name) {
        return AttachmentRegistry.create(Identifier.of("caveborn", "armor_" + name),
            b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    private static class State {
        ArmorSet full;
        int charges, souls, hits, fraction;
        long equippedAt, shieldEnd, zenithStart = -1, zenithEnd;
        long decoyEnd, rebirthEnd;
        boolean inZenith;
        float hearts;
        final List<SolarPhantom> miners = new ArrayList<>();
    }

    private static State state(PlayerEntity player) {
        return player.getAttachedOrCreate(STATE, State::new);
    }

    public static void register() {
        ArmorFeedback.register();
        SolarAvatar.register();
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (var player : world.getPlayers()) tick(world, player);
        });
    }

    public static void clearCooldowns(ServerPlayerEntity player) {
        // The deadlines belong to the wearer, even when the armor is stored elsewhere.
        for (var timer : List.of(DISCHARGE, DECOY, BASTION, ZENITH, ORBIT, REBIRTH, SolarAvatar.READY)) {
            player.removeAttached(timer);
        }
    }

    static void bonus(PlayerEntity player, RegistryEntry<EntityAttribute> attribute, double value) {
        var instance = player.getAttributeInstance(attribute);
        if (instance == null) return;
        var previous = instance.getModifier(BONUS);
        if (previous != null && previous.value() == value) return;
        if (previous != null) instance.removeModifier(BONUS);
        if (value != 0) instance.addTemporaryModifier(new EntityAttributeModifier(BONUS, value,
            attribute == EntityAttributes.MOVEMENT_SPEED || attribute == EntityAttributes.ATTACK_DAMAGE
                || attribute == EntityAttributes.ATTACK_SPEED ? EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
                : EntityAttributeModifier.Operation.ADD_VALUE));
    }

    private static void tick(ServerWorld world, ServerPlayerEntity player) {
        State s = state(player);
        long now = world.getTime();
        ArmorSet full = ArmorSet.of(player.getEquippedStack(net.minecraft.entity.EquipmentSlot.HEAD));
        if (full != null && (!player.isAlive() || !full.full(player))) full = null;
        if (s.full != full) {
            s.full = full;
            s.equippedAt = now;
            if (full != null) {
                player.sendMessage(Text.translatable("armor.caveborn.complete", Text.translatable(full.key))
                    .formatted(Formatting.GOLD), true);
                world.spawnParticles(net.minecraft.particle.TintedParticleEffect.create(ParticleTypes.FLASH, 0xffffce54), player.getX(), player.getY()+1, player.getZ(), 1, 0, 0, 0, 0);
                world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY()+1, player.getZ(), 32, .45, .55, .45, .16);
                world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, .65f, 1.65f);
                world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1f, 1.25f);
            }
        }
        if (full != LEATHER || player.isOnGround() || player.isTouchingWater() || player.hasVehicle()) {
            if (player.hasAttached(AIR_JUMP)) player.removeAttached(AIR_JUMP);
        } else if (player.getPlayerInput().jump()) glide(player);
        int leather = LEATHER.count(player), iron = IRON.count(player);
        bonus(player, EntityAttributes.MOVEMENT_SPEED, leather >= 2 ? .12 : leather == 1 ? .05 : 0);
        bonus(player, EntityAttributes.ARMOR, NETHERITE.count(player) >= 2 ? 3 : 0);
        if (s.shieldEnd != 0 && (now >= s.shieldEnd || full != IRON)) {
            s.shieldEnd = 0;
            float left = s.hearts;
            s.hearts = 0;
            player.setAbsorptionAmount(Math.max(0, player.getAbsorptionAmount() - left));
            bonus(player, EntityAttributes.MAX_ABSORPTION, 0);
        }
        if (full == IRON && s.shieldEnd == 0 && player.getHealth() < player.getMaxHealth() * .4 && now >= player.getAttachedOrElse(BASTION, 0L)) {
            player.setAttached(BASTION, now + 900);
            s.shieldEnd = now + 200;
            bonus(player, EntityAttributes.MAX_ABSORPTION, 12);
            player.setAbsorptionAmount(player.getAbsorptionAmount() + 12);
            s.hearts = 12;
            Trigger.BASTION.send(player);
        }
        bonus(player, EntityAttributes.KNOCKBACK_RESISTANCE, s.shieldEnd > now ? 1 : iron >= 2 ? .3 : iron == 1 ? .1 : 0);
        if (full != COPPER) s.charges = 0;
        if (GOLDEN.count(player) < 2) s.hits = 0;
        if (s.inZenith && (now >= s.zenithEnd || full != GOLDEN)) {
            s.inZenith = false;
            s.zenithEnd = Math.min(now, s.zenithEnd);
        }
        if (full == GOLDEN) checkZenith(player);
        if (full != BRONZE) s.souls = 0;
        s.miners.removeIf(miner -> !miner.isAlive());
        int orbit = full == DIAMOND ? shards(player, now) : 0;
        if (orbit != player.getAttachedOrElse(SHARDS, 0)) player.setAttached(SHARDS, orbit);
        updateGauges(player, full, s, now, orbit);
    }

    private static void updateGauges(ServerPlayerEntity player, ArmorSet full, State s, long now, int orbit) {
        long active = 0, ready = 0;
        int aura = 0;
        if (full != null) switch (full) {
            case LEATHER -> aura = player.getAttachedOrElse(AIR_JUMP, false) ? 1 : 0;
            case COPPER -> {
                ready = player.getAttachedOrElse(DISCHARGE, 0L);
                aura = s.charges;
            }
            case CHAINMAIL -> {
                ready = player.getAttachedOrElse(DECOY, 0L);
                active = s.decoyEnd;
            }
            case IRON -> {
                ready = player.getAttachedOrElse(BASTION, 0L);
                active = s.shieldEnd;
                aura = active > now ? 1 : 0;
            }
            case GOLDEN -> {
                ready = player.getAttachedOrElse(ZENITH, 0L);
                active = s.zenithEnd;
                aura = s.inZenith ? 1 : 0;
            }
            case DIAMOND -> {
                if (orbit < 3) ready = player.getAttachedOrElse(ORBIT, 0L) - (2 - orbit) * 300L;
            }
            case NETHERITE -> {
                ready = player.getAttachedOrElse(REBIRTH, 0L);
                active = s.rebirthEnd;
                aura = active > now ? 1 : 0;
            }
            case BRONZE -> aura = s.souls;
            case NETHERITE_TITANIUM -> {
                active = player.getAttachedOrElse(SolarAvatar.UNTIL, 0L);
                ready = player.getAttachedOrElse(SolarAvatar.READY, 0L);
            }
        }
        if (aura != player.getAttachedOrElse(ArmorFeedback.AURA, 0)) player.setAttached(ArmorFeedback.AURA, aura);
        if (full == null && s.hits == 0 && !player.hasAttached(ArmorFeedback.GAUGES)) return;
        var gauges = new Gauges(s.charges, s.souls, s.miners.size(), s.hits,
            active > now ? active : 0, ready > now ? ready : 0);
        if (gauges.equals(Gauges.EMPTY)) {
            if (player.hasAttached(ArmorFeedback.GAUGES)) player.removeAttached(ArmorFeedback.GAUGES);
        } else if (!gauges.equals(player.getAttached(ArmorFeedback.GAUGES))) {
            player.setAttached(ArmorFeedback.GAUGES, gauges);
        }
    }

    public static void glide(PlayerEntity player) {
        if (!player.getAttachedOrElse(AIR_JUMP, false) || player.getAbilities().flying || player.isInFluid()
            || player.hasVehicle() || player.isOnGround() || !LEATHER.full(player)) return;
        var v = player.getVelocity();
        if (v.y < -.09) {
            player.setVelocity(v.x, -.09, v.z);
            player.fallDistance = 0;
        }
    }

    public static float absorptionChanging(ServerPlayerEntity player, float next) {
        State s = player.getAttached(STATE);
        if (s == null || s.hearts <= 0) return next;
        float consumed = Math.clamp(player.getAbsorptionAmount() - next, 0, s.hearts);
        s.hearts -= consumed;
        return next + consumed;
    }

    public static int gain(ServerPlayerEntity player, int amount) {
        int gold = GOLDEN.count(player);
        if (gold == 0 || amount <= 0) return amount;
        State s = state(player);
        s.fraction += amount * (gold >= 2 ? 35 : 15);
        int extra = s.fraction / 100;
        s.fraction %= 100;
        return amount + extra;
    }

    public static void checkZenith(ServerPlayerEntity player) {
        long now = player.getEntityWorld().getTime();
        if (SolarPointBank.getPoints(player) < SolarPointBank.MAX_POINTS || !GOLDEN.full(player)
            || now < player.getAttachedOrElse(ZENITH, 0L)) return;
        State s = state(player);
        if (s.inZenith) return;
        s.inZenith = true;
        Trigger.ZENITH.send(player);
        s.zenithStart = now;
        s.zenithEnd = now + 160;
        player.setAttached(ZENITH, now + 1200);
        if (s.full == GOLDEN && now != s.equippedAt) {
            player.sendMessage(Text.translatable(GOLDEN.key + ".4").formatted(Formatting.GOLD), true);
        }
    }

    public static boolean free(ServerPlayerEntity player) {
        State s = player.getAttached(STATE);
        return s != null && s.inZenith && player.getEntityWorld().getTime() < s.zenithEnd && GOLDEN.full(player);
    }

    // Only the ticks spent in Zenith count twice, including for a cooldown already in progress.
    public static long remaining(PlayerEntity player, long ready, long duration) {
        long now = player.getEntityWorld().getTime();
        if (ready <= now) return 0;
        long left = ready - now;
        if (GOLDEN.count(player) >= 2) left -= Math.round(duration * .1);
        State s = player.getAttached(STATE);
        if (s != null && s.zenithStart >= 0) {
            left -= Math.max(0, Math.min(now, s.zenithEnd) - Math.max(ready - duration, s.zenithStart));
        }
        return Math.max(0, left);
    }

    public static void hit(ServerPlayerEntity player, LivingEntity target) {
        if (target instanceof SolarPhantom || !BladeDanceHandler.eligible(player, target)) return;
        State s = state(player);
        if (NETHERITE_TITANIUM.full(player)) SolarAvatar.hit(player, target);
        if (GOLDEN.count(player) >= 2 && ++s.hits == 3) {
            s.hits = 0;
            Trigger.POINTS.send(player, target.getBoundingBox().getCenter(), player.getEyePos());
            SolarPointBank.awardFixed(player, 5);
        }
        if (s.souls > 0 && BRONZE.full(player) && s.miners.size() < 3 && target.isAlive()) {
            var miner = SolarPhantom.summon(player, ModEntities.SOLAR_MINER);
            if (miner != null) {
                miner.setTarget(target);
                s.miners.add(miner);
                Trigger.MINER.send(player, miner.getEntityPos(), target.getBoundingBox().getCenter());
                s.souls--;
            }
        }
    }

    public static boolean hostile(LivingEntity entity) {
        return entity instanceof HostileEntity || entity instanceof CityMob city && !city.kind.friendly()
            || entity.getType().getSpawnGroup() == net.minecraft.entity.SpawnGroup.MONSTER;
    }

    public static void kill(ServerPlayerEntity player, LivingEntity killed) {
        int count = BRONZE.count(player);
        if (count == 0 || !hostile(killed) || !BladeDanceHandler.eligible(player, killed)) return;
        Trigger.HARVEST.send(player, killed.getBoundingBox().getCenter(), player.getEyePos());
        player.heal(count >= 2 ? 2 : 1);
        if (count >= 2) SolarPointBank.addPoints(player, 3);
        if (count == 4) {
            State s = state(player);
            s.souls = Math.min(5, s.souls + 1);
        }
    }

    private static int shards(ServerPlayerEntity player, long now) {
        long missing = Math.max(0, player.getAttachedOrElse(ORBIT, 0L) - now);
        return 3 - (int)((missing + 299) / 300);
    }

    public static boolean block(ServerWorld world, ServerPlayerEntity player, DamageSource source) {
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (source.isIn(DamageTypeTags.IS_FIRE) && NETHERITE.full(player)) return true;
        if (!(source.getAttacker() instanceof LivingEntity attacker) || attacker == player || source.isOf(DamageTypes.THORNS)) return false;
        long now = world.getTime();
        int chain = CHAINMAIL.count(player);
        if (chain > 0 && world.random.nextInt(100) < (chain == 4 ? 12 : chain >= 2 ? 8 : 3)) {
            world.spawnParticles(ParticleTypes.CLOUD, player.getX(), player.getY()+1, player.getZ(), 12, .3, .45, .3, .04);
            if (chain == 4) {
                player.heal(4);
                if (now >= player.getAttachedOrElse(DECOY, 0L)) {
                    player.setAttached(DECOY, now + 300);
                    state(player).decoyEnd = now + 60;
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 60, 0, false, false));
                    SolarPhantom.summon(player, ModEntities.SOLAR_DOUBLE);
                    Trigger.DOUBLE.send(player);
                    return true;
                }
            }
            Trigger.DODGE.send(player);
            return true;
        }
        if (DIAMOND.full(player) && shards(player, now) > 0) {
            player.setAttached(ORBIT, Math.max(now, player.getAttachedOrElse(ORBIT, 0L)) + 300);
            Trigger.SHARD.send(player, player.getBoundingBox().getCenter(), attacker.getBoundingBox().getCenter());
            retaliate(world, player, attacker, 6);
            return true;
        }
        return false;
    }

    public static float damage(LivingEntity victim, DamageSource source, float damage) {
        if (damage <= 0 || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return damage;
        if (source.getAttacker() instanceof ServerPlayerEntity owner && victim.isOnFire()
            && !source.isOf(DamageTypes.THORNS) && NETHERITE.count(owner) >= 2) damage *= 1.1f;
        if (!(victim instanceof ServerPlayerEntity player)) return damage;
        if (source.isIn(DamageTypeTags.IS_FIRE)) {
            int n = NETHERITE.count(player);
            if (n > 0) damage *= n == 4 ? 0 : n >= 2 ? .4f : .75f;
        }
        if (source.isIn(DamageTypeTags.IS_FALL) && LEATHER.count(player) >= 2) damage *= .7f;
        if (!source.isIn(DamageTypeTags.BYPASSES_ARMOR) && !source.isIn(DamageTypeTags.IS_FIRE)
            && IRON.count(player) >= 2) damage *= .92f;
        return damage;
    }

    public static void afterDamage(ServerWorld world, ServerPlayerEntity player, DamageSource source, float damage) {
        if (damage <= 0 || source.isOf(DamageTypes.THORNS) || !(source.getAttacker() instanceof LivingEntity attacker)
            || attacker == player || !attacker.isAlive()) return;
        int diamond = DIAMOND.count(player), copper = COPPER.count(player);
        if (diamond > 0) {
            Trigger.REFLECT.send(player, player.getBoundingBox().getCenter(), attacker.getBoundingBox().getCenter());
            retaliate(world, player, attacker, damage * (diamond >= 2 ? .15f : .05f));
        }
        if (copper == 0) return;
        if (world.random.nextInt(100) < (copper >= 2 ? 25 : 10)) {
            Trigger.SPARK.send(player, player.getBoundingBox().getCenter(), attacker.getBoundingBox().getCenter());
            retaliate(world, player, attacker, copper >= 2 ? 4 : 2);
        }
        if (copper != 4) return;
        State s = state(player);
        s.charges = Math.min(5, s.charges + (world.isThundering() ? 2 : 1));
        if (s.charges == 5 && world.getTime() >= player.getAttachedOrElse(DISCHARGE, 0L)) {
            s.charges = 0;
            player.setAttached(DISCHARGE, world.getTime() + 240);
            burst(world, player, 8, 5, true, attacker);
        }
    }

    private static void retaliate(ServerWorld world, ServerPlayerEntity player, LivingEntity enemy, float damage) {
        if (BladeDanceHandler.eligible(player, enemy) && !(enemy instanceof SolarPhantom) && enemy.isAlive()) {
            ((ru.purpir.element.reactions.ElementalReaction.PeriodicDamage) enemy)
                .caveborn$spellDamage(world, world.getDamageSources().thorns(player), damage);
        }
    }

    private static void burst(ServerWorld world, ServerPlayerEntity player, int radius, int max, boolean electric, LivingEntity attacker) {
        var targets = world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(radius),
            e -> (e == attacker || hostile(e)) && e.isAlive() && player.squaredDistanceTo(e) <= radius * radius && BladeDanceHandler.eligible(player, e));
        Vec3d from = player.getBoundingBox().getCenter();
        targets.sort(Comparator.comparingDouble(e -> player.squaredDistanceTo(e)));
        for (var target : targets.stream().limit(max).toList()) {
            if (electric) Trigger.DISCHARGE.send(player, from, target.getBoundingBox().getCenter());
            else target.setOnFireFor(5);
            retaliate(world, player, target, 8);
            from = target.getBoundingBox().getCenter();
        }
        world.playSound(null, player.getBlockPos(), electric ? SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT : SoundEvents.ENTITY_GENERIC_EXPLODE.value(),
            SoundCategory.PLAYERS, .8f, 1.3f);
    }

    public static boolean revive(ServerPlayerEntity player, DamageSource source) {
        if (!NETHERITE.full(player) || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        ServerWorld world = player.getEntityWorld();
        if (world.getTime() < player.getAttachedOrElse(REBIRTH, 0L)) return false;
        player.setAttached(REBIRTH, world.getTime() + 3600);
        state(player).rebirthEnd = world.getTime() + 120;
        Trigger.REBIRTH.send(player);
        player.setHealth(2);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 120, 1));
        world.spawnParticles(ParticleTypes.FLAME, player.getX(), player.getY()+1, player.getZ(), 80, 1, .6, 1, .15);
        burst(world, player, 5, Integer.MAX_VALUE, false, source.getAttacker() instanceof LivingEntity e ? e : null);
        return true;
    }
}
