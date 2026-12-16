package ru.purpir.bestiary;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;

import java.util.List;

/** A delivery is a snapshot. Later changes to rewards must not alter existing attachments. */
public record Mail(String id, long received, ItemStack reward, boolean claimed) {
    static final Codec<Mail> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.fieldOf("id").forGetter(Mail::id),
        Codec.LONG.fieldOf("received").forGetter(Mail::received),
        ItemStack.OPTIONAL_CODEC.fieldOf("reward").forGetter(Mail::reward),
        Codec.BOOL.fieldOf("claimed").forGetter(Mail::claimed)
    ).apply(i, Mail::new));

    private static final PacketCodec<RegistryByteBuf, Mail> PACKET = PacketCodec.tuple(
        PacketCodecs.STRING, Mail::id, PacketCodecs.LONG, Mail::received,
        ItemStack.OPTIONAL_PACKET_CODEC, Mail::reward, PacketCodecs.BOOLEAN, Mail::claimed, Mail::new);

    public boolean pending() {
        return !claimed && !reward.isEmpty();
    }

    public enum Notice { NONE, ARRIVED, NO_ROOM }

    public record Inbox(List<Mail> letters, Notice notice) implements CustomPayload {
        public static final Id<Inbox> ID = new Id<>(Identifier.of(Caveborn.MOD_ID, "inbox"));
        public static final PacketCodec<RegistryByteBuf, Inbox> CODEC = PacketCodec.tuple(
            PACKET.collect(PacketCodecs.toList()), Inbox::letters,
            PacketCodecs.STRING.xmap(Notice::valueOf, Notice::name), Inbox::notice, Inbox::new);

        @Override public Id<Inbox> getId() { return ID; }
    }

    public record Claim(String id) implements CustomPayload {
        public static final Id<Claim> ID = new Id<>(Identifier.of(Caveborn.MOD_ID, "claim_mail"));
        public static final PacketCodec<RegistryByteBuf, Claim> CODEC = PacketCodec.tuple(
            PacketCodecs.string(128), Claim::id, Claim::new);

        @Override public Id<Claim> getId() { return ID; }
    }
}
