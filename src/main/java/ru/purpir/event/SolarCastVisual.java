package ru.purpir.event;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.Caveborn;

import java.util.ArrayList;
import java.util.List;

/** A transient cast snapshot, not an entity or a stream of per-tick particles. */
public record SolarCastVisual(Kind kind, Vec3d origin, Vec3d axis, int length, long start) {
    public enum Kind { HORN, FLINT, NOVA, BEAM }
    private static final int MAX_ACTIVE = 96;
    private static final AttachmentType<List<SolarCastVisual>> CASTS = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "solar_cast_visuals"), b -> b.syncWith(PacketCodec.tuple(
            PacketCodecs.indexed(i -> Kind.values()[i], Kind::ordinal), SolarCastVisual::kind,
            Vec3d.PACKET_CODEC, SolarCastVisual::origin,
            Vec3d.PACKET_CODEC, SolarCastVisual::axis,
            PacketCodecs.VAR_INT, SolarCastVisual::length,
            PacketCodecs.VAR_LONG, SolarCastVisual::start,
            SolarCastVisual::new).collect(PacketCodecs.toList(MAX_ACTIVE)), AttachmentSyncPredicate.all()));

    public int duration() {
        return switch (kind) {
            case HORN -> SolarHornAbility.TRAVEL + 10;
            case FLINT -> 16 + 2 * length;
            case NOVA -> 16;
            case BEAM -> 24;
        };
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(SolarCastVisual::expire);
    }

    public static List<SolarCastVisual> active(World world) {
        return world.getAttachedOrElse(CASTS, List.of());
    }

    public static void horn(ServerWorld world, Vec3d center) {
        burst(world, Kind.HORN, center);
    }

    public static void burst(ServerWorld world, Kind kind, Vec3d center) {
        emit(world, new SolarCastVisual(kind, center, Vec3d.ZERO, 0, world.getTime()));
    }

    public static void flint(ServerWorld world, BlockPos first, Direction direction, int length) {
        if (length <= 0 || length > 7 || !direction.getAxis().isHorizontal()) return;
        emit(world, new SolarCastVisual(Kind.FLINT, first.toBottomCenterPos(), Vec3d.of(direction.getVector()), length, world.getTime()));
    }

    private static void emit(ServerWorld world, SolarCastVisual cast) {
        var casts = new ArrayList<>(active(world));
        if (casts.size() >= MAX_ACTIVE) casts.removeFirst();
        casts.add(cast);
        world.setAttached(CASTS, List.copyOf(casts));
    }

    private static void expire(ServerWorld world) {
        var casts = active(world);
        if (casts.isEmpty()) return;
        long now = world.getTime();
        var remaining = casts.stream().filter(cast -> now - cast.start() < cast.duration()).toList();
        if (remaining.size() == casts.size()) return;
        if (remaining.isEmpty()) world.removeAttached(CASTS);
        else world.setAttached(CASTS, remaining);
    }
}
