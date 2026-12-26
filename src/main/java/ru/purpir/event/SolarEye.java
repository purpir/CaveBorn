package ru.purpir.event;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.Caveborn;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.eventaltar.EventAltarHandler;

public final class SolarEye {
    private static final int RANGE = 64, AIM = 40, DELAY = 20;
    private record Focus(LivingEntity target, long start) {}
    private static final AttachmentType<Focus> FOCUS = AttachmentRegistry.create(Identifier.of(Caveborn.MOD_ID, "eye_focus"));
    public static final AttachmentType<Integer> MARK = AttachmentRegistry.create(Identifier.of(Caveborn.MOD_ID, "eye_mark"),
        b -> b.syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.all()));

    private SolarEye() {}

    static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (var player : world.getPlayers()) tick(world, player);
        });
    }

    private static boolean sunny(ServerWorld world) {
        long time = Math.floorMod(world.getTimeOfDay(), 24000L);
        return world.getRegistryKey() == World.OVERWORLD && (time < 13000 || time >= 23000)
            && !world.isRaining() && !world.isThundering();
    }

    private static LivingEntity aim(ServerPlayerEntity player) {
        Vec3d eye = player.getEyePos();
        Vec3d end = player.raycast(RANGE, 1, false).getPos();
        var hit = ProjectileUtil.raycast(player, eye, end, player.getBoundingBox().stretch(end.subtract(eye)).expand(1),
            e -> e instanceof LivingEntity target && SolarArsenal.enemy(player, target), eye.squaredDistanceTo(end));
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    private static void tick(ServerWorld world, ServerPlayerEntity player) {
        var stack = player.getActiveItem();
        boolean viewing = stack.isOf(Items.SPYGLASS) && SolarInfusionSystem.isInfused(stack);
        Focus focus = player.getAttached(FOCUS);
        if (!viewing && focus == null) return;
        if (!player.isAlive() || player.isSpectator() || !sunny(world)) {
            if (viewing && player.getItemUseTime() == 1) player.sendMessage(Text.translatable("ability.caveborn.eye.sun"), true);
            reset(player);
            return;
        }
        if (player.hasAttached(MARK)) {
            // Once marked, the enemy can move and the caster can lower the spyglass.
            if (focus == null || focus.target.getEntityWorld() != world || !SolarArsenal.enemy(player, focus.target)) {
                reset(player);
            } else if (world.getTime() - focus.start >= AIM + DELAY) {
                reset(player);
                beam(world, player, focus.target);
            }
            return;
        }
        LivingEntity target = viewing && !player.getItemCooldownManager().isCoolingDown(stack) ? aim(player) : null;
        if (target == null) {
            reset(player);
        } else if (focus == null || focus.target != target) {
            player.setAttached(FOCUS, new Focus(target, world.getTime()));
        } else if (world.getTime() - focus.start >= AIM) {
            player.setAttached(MARK, target.getId());
            player.getItemCooldownManager().set(stack, 600);
            EventAltarHandler.onSolarItemUsed(player, stack);
            world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1, 1.7F);
        }
    }

    private static void reset(ServerPlayerEntity player) {
        player.removeAttached(FOCUS);
        player.removeAttached(MARK);
    }

    private static void beam(ServerWorld world, ServerPlayerEntity owner, LivingEntity target) {
        Vec3d center = target.getEntityPos();
        var ground = target.getBlockPos();
        SolarCastVisual.burst(world, SolarCastVisual.Kind.BEAM, center);
        for (var other : SolarArsenal.enemies(world, owner, target.getBoundingBox().getCenter(), 2.5)) {
            if (other != target) SolarArsenal.strike(world, owner, other, center, 8, 0);
        }
        SolarArsenal.strike(world, owner, target, center, 20, 0);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (x * x + z * z <= 6) SolarArsenal.ignite(world, owner, ground.add(x, 0, z));
        }
        world.spawnParticles(ParticleTypes.LAVA, center.x, center.y + .2, center.z, 32, 1, .2, 1, .05);
        world.playSound(null, ground, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 1, 1.3F);
    }
}
