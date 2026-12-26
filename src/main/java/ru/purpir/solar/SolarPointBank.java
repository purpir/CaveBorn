package ru.purpir.solar;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import ru.purpir.network.ModPackets;
import ru.purpir.event.SolarArmor;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.util.Identifier;

public class SolarPointBank {
    public static final int MAX_POINTS = 100;
    public static final int VOID_WOUND_GAIN = 5;
    public static final int VACUUMITE_SWORD_COST = 70;

    private static final AttachmentType<Integer> POINTS = AttachmentRegistry.create(
        Identifier.of("caveborn", "solar_points"), b -> b.persistent(Codec.intRange(0, MAX_POINTS)).copyOnDeath());

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sync(handler.player));
    }

    public static int getPoints(PlayerEntity player) {
        return player.getAttachedOrElse(POINTS, 0);
    }

    public static void addVoidWoundPoints(ServerPlayerEntity player) {
        addPoints(player, VOID_WOUND_GAIN);
    }

    public static void addPoints(ServerPlayerEntity player, int amount) {
        awardFixed(player, SolarArmor.gain(player, amount));
    }

    public static void reset(ServerPlayerEntity player) {
        player.removeAttached(POINTS);
        sync(player);
    }

    public static void awardFixed(ServerPlayerEntity player, int amount) {
        int previous = getPoints(player);
        int updated = Math.min(MAX_POINTS, previous + Math.max(0, amount));
        if (updated != previous) {
            player.setAttached(POINTS, updated);
            SolarArmor.checkZenith(player);
            sync(player);
        }
    }

    public static boolean trySpendPoints(ServerPlayerEntity player, int amount) {
        if (SolarArmor.free(player)) return true;
        int points = getPoints(player);
        if (points < amount) {
            sync(player);
            return false;
        }
        player.setAttached(POINTS, points - amount);
        sync(player);
        return true;
    }

    public static void sync(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, ModPackets.SolarPointsPayload.ID)) {
            ServerPlayNetworking.send(player, new ModPackets.SolarPointsPayload(getPoints(player)));
        }
    }
}
