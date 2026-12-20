package ru.purpir.solar;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import ru.purpir.network.ModPackets;
import ru.purpir.event.SolarArmor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SolarPointBank {
    public static final int MAX_POINTS = 100;
    public static final int VOID_WOUND_GAIN = 5;
    public static final int VACUUMITE_SWORD_COST = 70;

    private static final Map<UUID, Integer> POINTS = new HashMap<>();

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sync(handler.player));
    }

    public static int getPoints(PlayerEntity player) {
        return POINTS.getOrDefault(player.getUuid(), 0);
    }

    public static void addVoidWoundPoints(ServerPlayerEntity player) {
        addPoints(player, VOID_WOUND_GAIN);
    }

    public static void addPoints(ServerPlayerEntity player, int amount) {
        awardFixed(player, SolarArmor.gain(player, amount));
    }

    public static void reset(ServerPlayerEntity player) {
        POINTS.remove(player.getUuid());
        sync(player);
    }

    public static void awardFixed(ServerPlayerEntity player, int amount) {
        int previous = getPoints(player);
        int updated = Math.min(MAX_POINTS, previous + Math.max(0, amount));
        if (updated != previous) {
            POINTS.put(player.getUuid(), updated);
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
        POINTS.put(player.getUuid(), points - amount);
        sync(player);
        return true;
    }

    public static void sync(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, ModPackets.SolarPointsPayload.ID)) {
            ServerPlayNetworking.send(player, new ModPackets.SolarPointsPayload(getPoints(player)));
        }
    }
}
