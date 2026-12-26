package ru.purpir.eventaltar;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.UUID;

public final class AltarRewards {
    public static final AttachmentType<UUID> RECIPIENT = AttachmentRegistry.create(
        Identifier.of("caveborn", "altar_recipient"), b -> b.persistent(Uuids.CODEC));
    private static final AttachmentType<Integer> LANDING = AttachmentRegistry.create(
        Identifier.of("caveborn", "altar_landing"));

    private AltarRewards() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(AltarFlight.ID, AltarFlight.CODEC);
    }

    static void deliver(ServerPlayerEntity player, ServerWorld world, BlockPos origin, List<ItemStack> rewards) {
        if (rewards.isEmpty()) return;
        var target = player.getEntityPos().add(0, .35, 0);
        var flight = route(world, Vec3d.ofCenter(origin), target);
        Vec3d axis = target.subtract(flight.start());
        Vec3d side = new Vec3d(-axis.z, 0, axis.x).normalize();
        for (int i = 0; i < rewards.size(); i++) {
            var stack = rewards.get(i).copy();
            if (stack.isEmpty()) continue;
            if (flight.ticks() > 0) {
                // The outside stacks fly a little lower. Narrow passages share the central route.
                double offset = rewards.size() == 1 ? 0 : 2.0 * i / (rewards.size() - 1) - 1;
                int ticks = Math.max(6, flight.ticks() - (int) Math.round(2 * offset * offset));
                var landing = target.add(side.multiply(.74 * offset));
                // Keep the fan on the player's footing when standing on a ledge or bridge.
                var below = BlockPos.ofFloored(landing.add(0, -.4, 0));
                if (!world.isChunkLoaded(below) || !world.getBlockState(below).isSolidBlock(world, below)) {
                    landing = target;
                }
                var arc = new AltarFlight(flight.start().add(side.multiply(.38 * offset)), landing, ticks);
                if (spawn(world, player, stack, clear(world, arc) ? arc : flight)) continue;
            }
            player.getInventory().insertStack(stack);
            if (!stack.isEmpty() && !spawn(world, player, stack, new AltarFlight(target, target, 0))) {
                player.giveOrDropStack(stack);
            }
        }
        world.playSound(null, origin, SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.BLOCKS, .85f, 1.45f);
        world.playSound(null, player.getBlockPos(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, .85f, 1.05f);
        for (var viewer : world.getPlayers()) {
            if (viewer.squaredDistanceTo(flight.start()) < 64 * 64 && ServerPlayNetworking.canSend(viewer, AltarFlight.ID)) {
                ServerPlayNetworking.send(viewer, flight);
            }
        }
    }

    private static AltarFlight route(ServerWorld world, Vec3d center, Vec3d target) {
        var delta = target.subtract(center);
        double lateral = Math.max(Math.abs(delta.x), Math.abs(delta.z));
        if (lateral > .65 && delta.lengthSquared() <= 24 * 24) {
            // The anchor is solid. Start just beyond its face, inside the gap between the two caps.
            var start = center.add(delta.x * .72 / lateral, -.15, delta.z * .72 / lateral);
            int length = (int) Math.min(20, 10 + Math.floor(start.distanceTo(target)));
            for (int ticks = length; ticks >= 6; ticks -= 2) {
                var flight = new AltarFlight(start, target, ticks);
                if (clear(world, flight)) return flight;
            }
        }
        // Blocked or distant: keep the flourish near the recipient, but never throw through a wall.
        return new AltarFlight(target, target, 0);
    }

    private static boolean clear(ServerWorld world, AltarFlight flight) {
        if (flight.velocity().lengthSquared() > 2.25) return false;
        Vec3d from = flight.start();
        for (int i = 1; i <= flight.ticks(); i++) {
            var to = flight.point(i);
            var path = new Box(from, to).expand(.14, .01, .14).stretch(0, .26, 0);
            for (var pos : BlockPos.iterate(path)) {
                if (!world.isChunkLoaded(pos) || !world.getWorldBorder().contains(pos) || world.isOutOfHeightLimit(pos)) return false;
                var state = world.getBlockState(pos);
                if (!state.getFluidState().isEmpty() || state.isIn(BlockTags.FIRE) || state.isOf(Blocks.CACTUS)
                        || state.isOf(Blocks.NETHER_PORTAL) || state.isOf(Blocks.END_PORTAL)
                        || !state.getCollisionShape(world, pos).isEmpty()) return false;
            }
            from = to;
        }
        return true;
    }

    private static boolean spawn(ServerWorld world, ServerPlayerEntity player, ItemStack stack, AltarFlight flight) {
        var start = flight.start();
        var v = flight.velocity();
        var item = new ItemEntity(world, start.x, start.y, start.z, stack, v.x, v.y, v.z);
        item.setOwner(player.getUuid());
        item.setAttached(RECIPIENT, player.getUuid());
        if (flight.ticks() > 0) {
            item.setPickupDelay(flight.ticks());
            item.setAttached(LANDING, flight.ticks());
        }
        return world.spawnEntity(item);
    }

    public static void slowOnArrival(ItemEntity item) {
        Integer ticks = item.getAttached(LANDING);
        if (ticks != null && item.getItemAge() >= ticks) {
            item.removeAttached(LANDING);
            item.setVelocity(Vec3d.ZERO);
            item.velocityDirty = true;
        }
    }
}
