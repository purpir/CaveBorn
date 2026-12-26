package ru.purpir.eventaltar;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** One arc per payout. The client can draw the entire trail without per-tick packets. */
public record AltarFlight(Vec3d start, Vec3d end, int ticks) implements CustomPayload {
    public static final Id<AltarFlight> ID = new Id<>(Identifier.of("caveborn", "altar_flight"));
    public static final PacketCodec<RegistryByteBuf, AltarFlight> CODEC = PacketCodec.tuple(
        Vec3d.PACKET_CODEC, AltarFlight::start, Vec3d.PACKET_CODEC, AltarFlight::end,
        PacketCodecs.VAR_INT, AltarFlight::ticks, AltarFlight::new);

    @Override public Id<AltarFlight> getId() { return ID; }

    // ItemEntity subtracts gravity before moving, then applies air drag.
    private static double distanceFactor(double time) {
        return (1 - Math.pow(.98, time)) / .02;
    }

    public Vec3d velocity() {
        if (ticks == 0) return Vec3d.ZERO;
        return end.subtract(start).add(0, 2 * ticks, 0).multiply(1 / distanceFactor(ticks)).add(0, -1.96, 0);
    }

    public Vec3d point(double time) {
        if (ticks == 0) return start;
        return start.add(velocity().add(0, 1.96, 0).multiply(distanceFactor(time))).add(0, -2 * time, 0);
    }
}
