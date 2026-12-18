package ru.purpir.element.reactions;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.item.TridentItem;
import net.minecraft.item.WindChargeItem;
import net.minecraft.item.ThrowablePotionItem;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.TrailParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.city.CityMob;
import ru.purpir.element.Element;
import ru.purpir.element.elements.*;

import java.util.List;

/** Server-owned reaction state. Only transitions, strikes and bud growth need a client update. */
public final class ElementalReaction extends Reaction {
    public enum Kind { BOILING, BLOOM, FREEZE, CHILL, THORNS }
    public record Effect(Kind kind, long start, int stacks, long strike, int spent) {
        Effect(Kind kind, long start) { this(kind, start, 0, -1, 0); }
        public int buds() { return kind == Kind.BLOOM ? stacks : 0; }
    }

    private static final DustParticleEffect VIOLET = new DustParticleEffect(0xa056ff, .67f);
    private static final DustParticleEffect CRIMSON = new DustParticleEffect(0xf9124a, .75f);
    private static final Identifier SLOW = Identifier.of(Caveborn.MOD_ID, "reaction_slow");
    private static final AttachmentType<Integer> GROWTH = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "bloom_growth"));
    private static final AttachmentType<Long> NEXT_FREEZE = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "next_freeze"));
    private static final AttachmentType<Effect> EFFECT = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "reaction"), b -> b.syncWith(PacketCodec.tuple(
            PacketCodecs.indexed(i -> Kind.values()[i], Kind::ordinal), Effect::kind,
            PacketCodecs.VAR_LONG, Effect::start, PacketCodecs.VAR_INT, Effect::stacks,
            PacketCodecs.VAR_LONG, Effect::strike, PacketCodecs.VAR_INT, Effect::spent,
            Effect::new), Moonlight.VISIBLE_TARGET));

    private final Kind kind;

    private ElementalReaction(String id, Kind kind, Element first, Element second) {
        super(id, Text.translatable("reaction.caveborn." + id), List.of(first, second));
        this.kind = kind;
    }

    static void register() {
        ReactionManager.register(new ElementalReaction("boiling", Kind.BOILING, FireElement.INSTANCE, WaterElement.INSTANCE));
        ReactionManager.register(new ElementalReaction("flame_bloom", Kind.BLOOM, FireElement.INSTANCE, GrassElement.INSTANCE));
        ReactionManager.register(new ElementalReaction("freeze", Kind.FREEZE, WaterElement.INSTANCE, IceElement.INSTANCE));
        ReactionManager.register(new ElementalReaction("frost_thorns", Kind.THORNS, IceElement.INSTANCE, GrassElement.INSTANCE));
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!frozen(player)) return ActionResult.PASS;
            var item = player.getStackInHand(hand).getItem();
            return item instanceof RangedWeaponItem || item instanceof TridentItem
                || item instanceof WindChargeItem || item instanceof ThrowablePotionItem
                ? ActionResult.FAIL : ActionResult.PASS;
        });
    }

    public static Effect effect(LivingEntity entity) {
        return entity.getAttached(EFFECT);
    }

    public static boolean frozen(LivingEntity entity) {
        Effect e = effect(entity);
        return e != null && e.kind == Kind.FREEZE || encased(entity);
    }

    public static boolean encased(LivingEntity entity) {
        return entity.getAttachedOrElse(Moonlight.FROZEN_UNTIL, 0L) > entity.getEntityWorld().getTime();
    }

    public static float healing(LivingEntity entity, float amount) {
        Effect e = effect(entity);
        if (e == null || e.kind != Kind.BOILING) return amount;
        return Moonlight.active(entity) ? 0 : amount * .5f;
    }

    public static boolean boss(LivingEntity entity) {
        return entity instanceof WitherEntity || entity instanceof EnderDragonEntity
            || entity instanceof CityMob mob && mob.kind.boss();
    }

    @Override public void onActivate(Entity entity) {
        if (!(entity instanceof LivingEntity target)) return;
        ServerWorld world = (ServerWorld) target.getEntityWorld();
        if (kind == Kind.FREEZE) {
            freeze(world, target);
            return;
        }
        target.setAttached(EFFECT, new Effect(kind, world.getTime()));
        if (kind == Kind.THORNS) {
            slow(target, Moonlight.active(target) ? .45 : .30);
            sound(world, target, SoundEvents.BLOCK_AMETHYST_CLUSTER_PLACE, 1.25f);
        } else if (kind == Kind.BLOOM) {
            target.setAttached(GROWTH, Moonlight.active(target) ? 2 : 1);
        } else if (kind == Kind.BOILING) {
            sound(world, target, SoundEvents.BLOCK_FIRE_EXTINGUISH, 1.65f);
        }
    }

    void moonChanged(Entity entity, boolean lunar) {
        if (!(entity instanceof LivingEntity target)) return;
        Effect e = effect(target);
        if (kind == Kind.THORNS) slow(target, lunar ? .45 : .30);
        if (e == null || lunar) return;
        if (kind == Kind.BLOOM && e.buds() > 5) {
            target.setAttached(EFFECT, new Effect(kind, e.start, 5, e.strike, e.spent));
        } else if (kind == Kind.THORNS) {
            target.setAttached(EFFECT, new Effect(kind, e.start));
        }
    }

    @Override public void tick(Entity entity) {
        if (!(entity instanceof LivingEntity target)) return;
        ServerWorld world = (ServerWorld) target.getEntityWorld();
        long now = world.getTime();
        Effect e = effect(target);
        boolean lunar = Moonlight.active(target);
        if (kind == Kind.FREEZE) {
            if (e == null) freeze(world, target);
            else if (now - e.start >= (lunar ? 120 : 80)) thaw(world, target, false);
            else if (e.kind == Kind.FREEZE) holdStill(target);
            return;
        }
        if (e == null) return;
        // Count the activation tick as the first of the allotted element ticks.
        long elapsed = now - e.start + 1;
        if (kind == Kind.BOILING && elapsed % 20 == 0) {
            float damage = target.getMaxHealth() * (lunar ? .03f : .02f);
            float health = target.getHealth();
            ((PeriodicDamage) target).caveborn$periodicDamage(world, boss(target) ? Math.min(lunar ? 8 : 5, damage) : damage);
            if (lunar) Moonlight.drain(world, target, health - target.getHealth());
            sound(world, target, SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 1.15f);
        } else if (kind == Kind.BLOOM && e.buds() < (lunar ? 7 : 5)) {
            int growth = target.getAttachedOrElse(GROWTH, 0) + (lunar ? 2 : 1);
            target.setAttached(GROWTH, growth % 40);
            if (growth < 40) return;
            target.setAttached(EFFECT, new Effect(kind, now, e.buds() + 1, e.strike, e.spent));
            sound(world, target, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, .85f + e.buds() * .18f);
        }
    }

    @Override public void onDeactivate(Entity entity) {
        if (!(entity instanceof LivingEntity target)) return;
        if (kind == Kind.THORNS || kind == Kind.FREEZE) slow(target, 0);
        if (kind == Kind.BLOOM) target.removeAttached(GROWTH);
        target.removeAttached(EFFECT);
    }

    private static void slow(LivingEntity target, double fraction) {
        var speed = target.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(SLOW);
        if (fraction > 0) speed.addTemporaryModifier(new EntityAttributeModifier(SLOW, -fraction,
            EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void freeze(ServerWorld world, LivingEntity target) {
        long now = world.getTime();
        if (target.getAttachedOrElse(NEXT_FREEZE, 0L) > now) return;
        boolean resistant = boss(target);
        target.setAttached(NEXT_FREEZE, now + 200);
        target.setAttached(EFFECT, new Effect(resistant ? Kind.CHILL : Kind.FREEZE, now));
        if (resistant) {
            slow(target, .75);
        } else {
            if (target instanceof MobEntity mob) mob.getNavigation().stop();
            target.clearActiveItem();
            holdStill(target);
        }
        sound(world, target, SoundEvents.BLOCK_GLASS_PLACE, .65f);
        snow(world, target, 24);
    }

    private static void holdStill(LivingEntity target) {
        target.setVelocity(0, 0, 0);
        target.fallDistance = 0;
    }

    private static void thaw(ServerWorld world, LivingEntity target, boolean shattered) {
        target.removeAttached(EFFECT);
        slow(target, 0);
        snow(world, target, shattered ? 44 : 14);
        if (shattered) {
            world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.PACKED_ICE.getDefaultState()),
                target.getX(), target.getBodyY(.55), target.getZ(), 38,
                target.getWidth() * .4, target.getHeight() * .36, target.getWidth() * .4, .18);
        }
        sound(world, target, SoundEvents.BLOCK_GLASS_BREAK, shattered ? 1.25f : .7f);
    }

    private static void shatter(ServerWorld world, LivingEntity target, LivingEntity attacker) {
        var owner = Moonlight.source(world, target);
        var center = target.getBoundingBox().getCenter();
        world.spawnParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 42, .24, .45, .24, .4);
        for (var other : world.getEntitiesByClass(LivingEntity.class, target.getBoundingBox().expand(5),
            e -> e != target && e != attacker && e != owner && e.isAlive() && !e.isSpectator()
                && !attacker.isTeammate(e) && target.squaredDistanceTo(e) <= 25 && !frozen(e)
                && (e instanceof Monster || e instanceof CityMob || e instanceof MobEntity mob && mob.getTarget() == attacker
                    || e instanceof PlayerEntity player && !player.isCreative()
                        && (!(attacker instanceof PlayerEntity p) || p.shouldDamagePlayer(player))))) {
            var end = other.getBoundingBox().getCenter();
            world.spawnParticles(new TrailParticleEffect(end, 0xc3deff, 6), center.x, center.y, center.z, 6, .24, .35, .24, 0);
            if (boss(other)) {
                other.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 4));
            } else {
                // A shard does not replace the target's own pair and can never shatter again.
                other.setAttached(Moonlight.FROZEN_UNTIL, world.getTime() + 40);
                if (other instanceof MobEntity mob) mob.getNavigation().stop();
                other.clearActiveItem();
                holdStill(other);
                snow(world, other, 16);
            }
        }
    }

    private static void snow(ServerWorld world, LivingEntity target, int count) {
        world.spawnParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getBodyY(.55), target.getZ(),
            count, target.getWidth() * .4, target.getHeight() * .35, target.getWidth() * .4, .11);
    }

    private static void sound(ServerWorld world, LivingEntity target, SoundEvent sound, float pitch) {
        world.playSound(null, target.getX(), target.getBodyY(.5), target.getZ(), sound, SoundCategory.NEUTRAL, .65f, pitch);
    }

    /** Called after armor and resistance, before absorption. A single hit cannot trigger itself. */
    public static float onHit(LivingEntity target, DamageSource source, float damage) {
        Effect e = effect(target);
        if (e == null || damage <= 0 || !(target.getEntityWorld() instanceof ServerWorld world)
            || !(source.getAttacker() instanceof LivingEntity attacker) || attacker == target
            || !physical(source)) return damage;
        boolean lunar = Moonlight.active(target);
        switch (e.kind) {
            case FREEZE -> {
                thaw(world, target, true);
                if (lunar) shatter(world, target, attacker);
                return damage * (lunar ? 2.25f : 1.75f);
            }
            case THORNS -> {
                int stacks = lunar ? e.stacks + 1 : 0;
                boolean burst = stacks == 5;
                target.setAttached(EFFECT, new Effect(e.kind, e.start, burst ? 0 : stacks, world.getTime(), burst ? 5 : 0));
                sound(world, target, SoundEvents.BLOCK_POINTED_DRIPSTONE_BREAK, 1.7f);
                snow(world, target, 10);
                float health = target.getHealth();
                float maxHealth = target.getMaxHealth();
                float bonus = health < maxHealth * .75f ? health * .025f + 5 : maxHealth * .025f;
                if (burst) {
                    bonus += maxHealth * .08f;
                    target.setAttached(Moonlight.ROOT_UNTIL, world.getTime() + 40);
                    holdStill(target);
                    sound(world, target, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, .65f);
                    world.spawnParticles(ParticleTypes.END_ROD, target.getX(), target.getBodyY(.52), target.getZ(),
                        35, .3, .46, .3, .24);
                }
                return damage + bonus;
            }
            case BLOOM -> {
                if (e.buds() == 0) return damage;
                long now = world.getTime();
                target.setAttached(EFFECT, new Effect(e.kind, now, 0, now, e.buds()));
                target.setAttached(GROWTH, 0);
                float excess = healing(attacker, e.buds()) - (attacker.getMaxHealth() - attacker.getHealth());
                attacker.heal(e.buds());
                if (lunar) Moonlight.overheal(attacker, excess);
                sound(world, target, SoundEvents.ITEM_FIRECHARGE_USE, 1.35f);
                var center = target.getBoundingBox().getCenter();
                var end = attacker.getBoundingBox().getCenter();
                for (int color : lunar ? new int[]{0xe50946, 0xe9dbff} : new int[]{0xff8616, 0xbcff53}) {
                    world.spawnParticles(new TrailParticleEffect(end, color, 12), center.x, center.y, center.z,
                        e.buds() * 2, .28, .42, .28, 0);
                }
                world.spawnParticles(lunar ? CRIMSON : ParticleTypes.FLAME, center.x, center.y, center.z,
                    e.buds() * 5, .25, .48, .25, .06);
                return damage + target.getMaxHealth() * .03f * e.buds();
            }
            default -> { return damage; }
        }
    }

    private static boolean physical(DamageSource source) {
        return source.isOf(DamageTypes.PLAYER_ATTACK) || source.isOf(DamageTypes.MACE_SMASH)
            || source.isOf(DamageTypes.MOB_ATTACK) || source.isOf(DamageTypes.MOB_ATTACK_NO_AGGRO)
            || source.isOf(DamageTypes.ARROW) || source.isOf(DamageTypes.TRIDENT)
            || source.isOf(DamageTypes.MOB_PROJECTILE);
    }

    public static void particles(LivingEntity target) {
        Effect e = effect(target);
        if (e == null || target.isInvisible()) return;
        var world = target.getEntityWorld();
        var random = world.random;
        double angle = random.nextDouble() * Math.TAU;
        double dx = Math.cos(angle), dz = Math.sin(angle);
        double x = target.getX() + dx * target.getWidth() * .52;
        double z = target.getZ() + dz * target.getWidth() * .52;
        double y = target.getBodyY(.15 + random.nextDouble() * .83);
        boolean lunar = Moonlight.active(target);
        switch (e.kind) {
            case BOILING -> {
                world.addParticleClient(ParticleTypes.BUBBLE_POP, x, y, z, dx * .02, .06, dz * .02);
                if (target.age % 2 == 0) world.addParticleClient(ParticleTypes.SPLASH, x, y, z, dx * .04, .13, dz * .04);
                if (target.age % (lunar ? 6 : 3) == 0) world.addParticleClient(ParticleTypes.WHITE_SMOKE, x, y, z, dx * .01, .07, dz * .01);
                if (!lunar && target.age % 5 == 0) world.addParticleClient(ParticleTypes.CLOUD, x, target.getBodyY(.9), z, 0, .08, 0);
                if (target.age % 4 == 0) world.addParticleClient(lunar ? VIOLET : ParticleTypes.SMALL_FLAME, x, y, z, 0, .035, 0);
            }
            case BLOOM -> {
                if (e.buds() > 0 && random.nextInt(7) < e.buds())
                    world.addParticleClient(lunar ? CRIMSON : ParticleTypes.SMALL_FLAME, x, y, z, dx * .018, .035, dz * .018);
            }
            default -> {
                if (target.age % 4 == 0) world.addParticleClient(ParticleTypes.SNOWFLAKE, x, y, z, 0, -.01, 0);
            }
        }
    }

    public interface PeriodicDamage {
        void caveborn$periodicDamage(ServerWorld world, float damage);
        void caveborn$spellDamage(ServerWorld world, DamageSource source, float damage);
    }
}
