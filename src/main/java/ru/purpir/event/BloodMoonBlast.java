package ru.purpir.event;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.Caveborn;

import java.util.ArrayList;
import java.util.List;

public record BloodMoonBlast(Vec3d center, long start, float radius) {
    public static final int DURATION = 12 * 20;
    private static final int PULSE = 20;
    private static final AttachmentType<List<BloodMoonBlast>> CLOUDS = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "blood_moon_blasts"), b -> b.syncWith(PacketCodec.tuple(
            Vec3d.PACKET_CODEC, BloodMoonBlast::center, PacketCodecs.VAR_LONG, BloodMoonBlast::start,
            PacketCodecs.FLOAT, BloodMoonBlast::radius, BloodMoonBlast::new
        ).collect(PacketCodecs.toList()), AttachmentSyncPredicate.all()));
    private static final AttachmentType<Long> NEXT_PULSE = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "blood_moon_next_pulse"));

    static void register() {
        ServerTickEvents.END_WORLD_TICK.register(BloodMoonBlast::tick);
    }

    public static List<BloodMoonBlast> clouds(World world) {
        return world.getAttachedOrElse(CLOUDS, List.of());
    }

    public static void spawn(ServerWorld world, CreeperEntity creeper) {
        var clouds = new ArrayList<>(clouds(world));
        clouds.add(new BloodMoonBlast(creeper.getEntityPos(), world.getTime(), creeper.isCharged() ? 12 : 7));
        world.setAttached(CLOUDS, List.copyOf(clouds));
    }

    public boolean contains(Vec3d point) {
        return center.squaredDistanceTo(point) <= radius * radius;
    }

    private static void tick(ServerWorld world) {
        var clouds = clouds(world);
        if (clouds.isEmpty()) return;
        long now = world.getTime();
        if (!BloodMoon.active(world) || now - clouds.getLast().start >= DURATION) {
            world.removeAttached(CLOUDS);
            return;
        }
        if (now - clouds.getFirst().start >= DURATION) {
            clouds = clouds.stream().filter(cloud -> now - cloud.start < DURATION).toList();
            world.setAttached(CLOUDS, clouds);
        }

        // A shared cooldown prevents overlapping clouds or crossing the rim from stacking pulses.
        for (var player : world.getPlayers()) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative()
                    || now < player.getAttachedOrElse(NEXT_PULSE, 0L)) continue;
            var position = player.getBoundingBox().getCenter();
            for (var cloud : clouds) {
                if (!cloud.contains(position)) continue;
                BloodMoon.extendCurse(player, PULSE);
                player.setAttached(NEXT_PULSE, now + PULSE);
                break;
            }
        }
    }
}
