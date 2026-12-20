package ru.purpir.solar;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

import static ru.purpir.solar.ArmorSet.*;

/** Replicate deadlines once. Clients animate the gauges against world time between changes. */
public final class ArmorFeedback {
    private ArmorFeedback() {}

    public record Gauges(int charges, int souls, int miners, int hits, long activeUntil, long readyAt) {
        public static final Gauges EMPTY = new Gauges(0, 0, 0, 0, 0, 0);
        static final PacketCodec<RegistryByteBuf, Gauges> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, Gauges::charges, PacketCodecs.VAR_INT, Gauges::souls,
            PacketCodecs.VAR_INT, Gauges::miners, PacketCodecs.VAR_INT, Gauges::hits,
            PacketCodecs.VAR_LONG, Gauges::activeUntil, PacketCodecs.VAR_LONG, Gauges::readyAt, Gauges::new);
    }

    public static final AttachmentType<Gauges> GAUGES = AttachmentRegistry.create(
        Identifier.of("caveborn", "armor_gauges"), b -> b.syncWith(Gauges.CODEC, AttachmentSyncPredicate.targetOnly()));
    // Public intensity controls the visible orbit, barrier or halo. No private timers are shared.
    public static final AttachmentType<Integer> AURA = AttachmentRegistry.create(
        Identifier.of("caveborn", "armor_aura"), b -> b.syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.all()));

    public enum Trigger {
        JUMP(LEATHER), SPARK(COPPER), DISCHARGE(COPPER), DODGE(CHAINMAIL), DOUBLE(CHAINMAIL),
        BASTION(IRON), POINTS(GOLDEN), ZENITH(GOLDEN), REFLECT(DIAMOND), SHARD(DIAMOND),
        REBIRTH(NETHERITE), HARVEST(BRONZE), MINER(BRONZE), AVATAR(NETHERITE_TITANIUM), BLAST(NETHERITE_TITANIUM);
        public final ArmorSet set;
        public final String key;
        Trigger(ArmorSet set) {
            this.set = set;
            this.key = "hud.caveborn.pulse." + name().toLowerCase(Locale.ROOT);
        }

        public void send(ServerPlayerEntity player) {
            send(player, player.getEntityPos(), player.getEntityPos());
        }

        public void send(ServerPlayerEntity player, Vec3d from, Vec3d to) {
            var pulse = new Pulse(player.getId(), this, from, to);
            for (var viewer : PlayerLookup.around(player.getEntityWorld(), player.getEntityPos(), 48)) {
                if (ServerPlayNetworking.canSend(viewer, Pulse.ID)) ServerPlayNetworking.send(viewer, pulse);
            }
        }
    }

    public record Pulse(int owner, Trigger trigger, Vec3d from, Vec3d to) implements CustomPayload {
        public static final Id<Pulse> ID = new Id<>(Identifier.of("caveborn", "armor_pulse"));
        static final PacketCodec<RegistryByteBuf, Pulse> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, Pulse::owner, PacketCodecs.VAR_INT.xmap(i -> Trigger.values()[i], Trigger::ordinal),
            Pulse::trigger, Vec3d.PACKET_CODEC, Pulse::from, Vec3d.PACKET_CODEC, Pulse::to, Pulse::new);
        @Override public Id<Pulse> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Pulse.ID, Pulse.CODEC);
    }
}
