package ru.purpir.event;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import ru.purpir.config.SolarAbilityConfig;
import ru.purpir.eventaltar.EventAltarHandler;
import ru.purpir.solar.BladeDance;
import ru.purpir.solar.BladeDance.Blade;
import ru.purpir.solar.BladeDance.Motion;
import ru.purpir.util.PetMobUtil;

import java.util.Comparator;
import java.util.List;

public final class BladeDanceHandler {
    private static final double RANGE = 16;

    private BladeDanceHandler() {}

    public static void register() {
        // Register synchronized attachments on both sides before the first player connects.
        BladeDance.COMBO.identifier();
        BladeEffects.STUN_UNTIL.identifier();
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
            BladeEffects.stunned(player) ? ActionResult.FAIL : ActionResult.PASS);
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (BladeEffects.stunned(player)) return ActionResult.FAIL;
            if (hand != Hand.MAIN_HAND || !player.isSneaking() || player.isSpectator()) return ActionResult.PASS;
            Blade blade = BladeDance.infused(player.getMainHandStack());
            if (blade == null) return ActionResult.PASS;
            if (player instanceof ServerPlayerEntity serverPlayer) launch(serverPlayer, blade);
            return ActionResult.SUCCESS;
        });
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (var player : world.getPlayers()) {
                Motion motion = player.getAttached(BladeDance.MOTION);
                if (motion == null || world.getTime() < motion.start() + motion.duration()) continue;
                player.removeAttached(BladeDance.MOTION);
                if (motion.volley() && player.isAlive() && !player.isSpectator()) land(world, player, motion);
            }
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) ->
            player.removeAttached(BladeDance.MOTION));
    }

    private static boolean enabled(Blade blade) {
        var config = SolarAbilityConfig.getInstance();
        return config.isAbilityEnabled("blade_dance") && config.isAbilityEnabled(blade.asString());
    }

    public static void hit(ServerPlayerEntity player, LivingEntity target, Blade blade, float damage,
                           float charge, boolean critical) {
        if (!enabled(blade) || player.isSpectator() || !eligible(player, target)) return;
        ServerWorld world = player.getEntityWorld();
        BladeDance before = BladeDance.of(player);
        if (critical || charge >= 1.0F) {
            BladeDance after = before.gain(blade, critical);
            if (after != before) player.setAttached(BladeDance.COMBO, after);
            if (after.blades().size() > before.blades().size()) {
                world.spawnParticles(ParticleTypes.END_ROD, player.getX(), player.getBodyY(0.7), player.getZ(),
                    12, 0.55, 0.25, 0.55, 0.025);
                world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                    SoundCategory.PLAYERS, 0.9f, 0.8f + 0.22f * after.blades().size());
            }
        }
        if (before.blades().isEmpty() || !target.isAlive()) return;
        player.setAttached(BladeDance.MOTION, new Motion(world.getTime(), before.blades(), List.of(target.getId()), 0));
        for (Blade echo : before.blades()) {
            if (!target.isAlive()) break;
            if (enabled(echo)) BladeEffects.strike(world, player, target, echo, damage * 0.25F);
        }
    }

    private static void launch(ServerPlayerEntity player, Blade blade) {
        var combo = BladeDance.of(player);
        if (!enabled(blade)) {
            player.sendMessage(Text.translatable("ability.caveborn.disabled").formatted(Formatting.RED), true);
            return;
        }
        if (combo.points() < BladeDance.MAX) {
            player.sendMessage(Text.translatable("ability.caveborn.blade_dance.charging", combo.points()), true);
            return;
        }

        ServerWorld world = player.getEntityWorld();
        Vec3d eye = player.getEyePos();
        Vec3d ray = player.getRotationVec(1).multiply(RANGE);
        var aimed = ProjectileUtil.raycast(player, eye, eye.add(ray), player.getBoundingBox().stretch(ray).expand(1),
            e -> e instanceof LivingEntity living && living.isAlive() && eligible(player, living), RANGE * RANGE);
        var targets = world.getEntitiesByClass(LivingEntity.class, player.getBoundingBox().expand(RANGE),
            e -> e.isAlive() && eligible(player, e) && player.squaredDistanceTo(e) <= RANGE * RANGE
                && (hostile(player, e) || aimed != null && aimed.getEntity() == e) && player.canSee(e));
        if (targets.isEmpty()) {
            player.sendMessage(Text.translatable("ability.caveborn.blade_dance.no_target"), true);
            return;
        }
        targets.sort(Comparator.comparingDouble(e ->
            aimed != null && aimed.getEntity() == e ? -1 : player.squaredDistanceTo(e)));
        List<Integer> ids = targets.stream().limit(combo.blades().size()).map(LivingEntity::getId).toList();
        float damage = (float) player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
        player.setAttached(BladeDance.MOTION, new Motion(world.getTime(), combo.blades(), ids, damage));
        player.removeAttached(BladeDance.COMBO);
        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP,
            SoundCategory.PLAYERS, 1.0F, 1.4F);
        EventAltarHandler.onSolarItemUsed(player, player.getMainHandStack());
    }

    private static void land(ServerWorld world, ServerPlayerEntity player, Motion motion) {
        for (int i = 0; i < motion.blades().size(); i++) {
            Blade blade = motion.blades().get(i);
            if (enabled(blade) && world.getEntityById(motion.target(i)) instanceof LivingEntity target
                    && target.isAlive() && eligible(player, target) && player.canSee(target)) {
                BladeEffects.strike(world, player, target, blade, motion.volleyDamage());
            }
        }
    }

    static boolean hostile(PlayerEntity player, LivingEntity entity) {
        return entity instanceof Monster || entity instanceof MobEntity mob && mob.getTarget() == player;
    }

    public static boolean eligible(PlayerEntity player, LivingEntity target) {
        if (target == player || target instanceof ArmorStandEntity || target.isSpectator() || player.isTeammate(target)
                || target instanceof TameableEntity tame && tame.isTamed() || PetMobUtil.getOwner(target).isPresent()) {
            return false;
        }
        return !(target instanceof PlayerEntity other) || !other.isCreative() && player.shouldDamagePlayer(other);
    }
}
