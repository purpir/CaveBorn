package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import ru.purpir.Caveborn;
import ru.purpir.api.SolarInfusionApi;

import java.util.List;
import java.util.Map;

public final class SolarArsenal {
    // Absent on vanilla fireballs, false on the primary, true on the eight fragments.
    public static final AttachmentType<Boolean> FRAGMENT = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "nova_fragment"),
        b -> b.persistent(Codec.BOOL).syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.all()));

    public static final AttachmentType<Boolean> HARPOON = AttachmentRegistry.create(Identifier.of(Caveborn.MOD_ID, "harpoon"),
        b -> b.syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.all()));

    public static final Map<Item, Identifier> COOLDOWNS = Map.of(
        Items.FISHING_ROD, Identifier.of(Caveborn.MOD_ID, "solar_harpoon"),
        Items.FIRE_CHARGE, Identifier.of(Caveborn.MOD_ID, "solar_nova"),
        Items.SPYGLASS, Identifier.of(Caveborn.MOD_ID, "solar_eye"));
    private static final int[] HEIGHTS = {0, 1, -1, 2, -2, 3, -3};

    private SolarArsenal() {}

    public static void register() {
        SolarInfusionApi.registerInfusable(Items.SNOWBALL);
        SolarInfusionApi.registerInfusable(Items.GOAT_HORN);
        SolarInfusionApi.registerInfusable(Items.FISHING_ROD);
        SolarInfusionApi.registerInfusable(Items.FIRE_CHARGE);
        SolarInfusionApi.registerInfusable(Items.SPYGLASS);
        SolarEye.register();
    }

    public static void clearCooldowns(ServerPlayerEntity player) {
        var manager = player.getItemCooldownManager();
        COOLDOWNS.values().forEach(manager::remove);
    }

    static boolean enemy(PlayerEntity owner, LivingEntity target) {
        return target.isAlive() && !target.isInvulnerable()
            && (target instanceof PlayerEntity || BladeDanceHandler.hostile(owner, target))
            && BladeDanceHandler.eligible(owner, target);
    }

    static List<LivingEntity> enemies(ServerWorld world, PlayerEntity owner, Vec3d center, double radius) {
        return world.getEntitiesByClass(LivingEntity.class, Box.of(center, radius * 2, radius * 2, radius * 2),
            target -> enemy(owner, target) && target.getBoundingBox().squaredMagnitude(center) <= radius * radius
                && world.raycast(new RaycastContext(center, target.getBoundingBox().getCenter(),
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, owner))
                    .getType() == HitResult.Type.MISS);
    }

    static void strike(ServerWorld world, PlayerEntity owner, LivingEntity target, Vec3d center, float damage, double push) {
        if (!target.damage(world, owner.getDamageSources().playerAttack(owner), damage) || !target.isAlive()) return;
        if (!target.isFireImmune()) target.setOnFireFor(5);
        if (push > 0) {
            Vec3d direction = target.getBoundingBox().getCenter().subtract(center).normalize();
            target.addVelocity(direction.multiply(push).add(0, .35, 0));
            target.velocityModified = true;
        }
    }

    static void ignite(ServerWorld world, PlayerEntity owner, BlockPos center) {
        if (!owner.canModifyBlocks() || !world.isChunkLoaded(center) || !world.getWorldBorder().contains(center)) return;
        for (int dy : HEIGHTS) {
            BlockPos pos = center.up(dy);
            if (!world.isInBuildLimit(pos) || !world.isAir(pos) || !world.getBlockState(pos.down()).isSolidBlock(world, pos.down())) continue;
            if (owner.canModifyAt(world, pos)) world.setBlockState(pos, AbstractFireBlock.getState(world, pos));
            return;
        }
    }
}
