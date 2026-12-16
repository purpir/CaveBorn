package ru.purpir.bestiary;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.server.network.ServerPlayerEntity;
import ru.purpir.Caveborn;
import ru.purpir.item.ModItems;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class Bestiary {
    private static final String VERSION = FabricLoader.getInstance().getModContainer(Caveborn.MOD_ID)
        .orElseThrow().getMetadata().getVersion().getFriendlyString();
    // Fixed campaign version. Do not advance it when releasing a new build.
    private static final String GUIDE_RELEASE = "1.5";
    private static final String GUIDE_MAIL = "guide_exchange";

    public static void register() {
        for (var serializer : List.of(RecipeSerializer.SHAPED, RecipeSerializer.SHAPELESS,
                RecipeSerializer.SMELTING, RecipeSerializer.BLASTING, RecipeSerializer.SMOKING,
                RecipeSerializer.CAMPFIRE_COOKING, RecipeSerializer.STONECUTTING, RecipeSerializer.SMITHING_TRANSFORM)) {
            RecipeSynchronization.synchronizeRecipeSerializer(serializer);
        }
        PayloadTypeRegistry.playS2C().register(Mail.Inbox.ID, Mail.Inbox.CODEC);
        PayloadTypeRegistry.playC2S().register(Mail.Claim.ID, Mail.Claim.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Mail.Claim.ID, (request, context) ->
            claim(context.player(), request.id()));

        Set<UUID> awaitingGuide = new HashSet<>();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var player = handler.player;
            var state = MailState.get(server);
            boolean firstVisit = state.account(player.getUuid()) == null;
            var account = state.login(player.getUuid(), VERSION);
            if (account.eligible(GUIDE_MAIL, GUIDE_RELEASE)) {
                if (exchange(player, state)) return;
                awaitingGuide.add(player.getUuid());
            }
            var inventory = player.getInventory();
            if (firstVisit && !hasBook(inventory)) {
                var book = new ItemStack(ModItems.BESTIARY);
                if (inventory.getEmptySlot() == -1) player.dropItem(book, false);
                else inventory.insertStack(book);
            }
            sync(player, state, Mail.Notice.NONE);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> awaitingGuide.remove(handler.player.getUuid()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (awaitingGuide.isEmpty() || server.getTicks() % 5 != 0) return;
            var state = MailState.get(server);
            for (var player : server.getPlayerManager().getPlayerList()) {
                if (awaitingGuide.contains(player.getUuid()) && exchange(player, state)) {
                    awaitingGuide.remove(player.getUuid());
                }
            }
        });
    }

    private static boolean hasBook(PlayerInventory inventory) {
        return inventory.contains(stack -> stack.isOf(ModItems.BESTIARY));
    }

    private static boolean exchange(ServerPlayerEntity player, MailState state) {
        var inv = player.getInventory();
        for (int slot = 0; slot < inv.size(); slot++) {
            var guide = inv.getStack(slot);
            if (!guide.isOf(ModItems.SOLAR_INFUSION_GUIDE)) continue;
            if (!deliver(player, state, GUIDE_MAIL, GUIDE_RELEASE, new ItemStack(Items.DIAMOND, 2))) return false;
            if (hasBook(inv)) inv.removeStack(slot, 1);
            else inv.setStack(slot, new ItemStack(ModItems.BESTIARY));
            inv.markDirty();
            player.currentScreenHandler.sendContentUpdates();
            return true;
        }
        return false;
    }

    /** Server-only delivery. An empty stack creates a letter with no attachment. */
    public static boolean send(ServerPlayerEntity player, String id, String release, ItemStack reward) {
        return deliver(player, MailState.get(player.getEntityWorld().getServer()), id, release, reward);
    }

    private static boolean deliver(ServerPlayerEntity player, MailState state, String id, String release, ItemStack reward) {
        var account = state.account(player.getUuid());
        if (account == null || !account.eligible(id, release)) return false;
        var letters = new ArrayList<>(account.letters());
        letters.addFirst(new Mail(id, System.currentTimeMillis(), reward.copy(), false));
        state.update(player.getUuid(), letters);
        sync(player, state, Mail.Notice.ARRIVED);
        return true;
    }

    private static void sync(ServerPlayerEntity player, MailState state, Mail.Notice notice) {
        ServerPlayNetworking.send(player, new Mail.Inbox(state.account(player.getUuid()).letters(), notice));
    }

    static void claim(ServerPlayerEntity player, String id) {
        if (!player.isAlive() || player.isSpectator() || !player.isHolding(ModItems.BESTIARY)) return;
        var state = MailState.get(player.getEntityWorld().getServer());
        var account = state.account(player.getUuid());
        if (account == null) return;
        for (var mail : account.letters()) {
            if (!mail.id().equals(id) || !mail.pending()) continue;
            if (!insertReward(player.getInventory(), mail.reward())) {
                sync(player, state, Mail.Notice.NO_ROOM);
                return;
            }
            var letters = new ArrayList<>(account.letters());
            letters.set(letters.indexOf(mail), new Mail(id, mail.received(), mail.reward(), true));
            state.update(player.getUuid(), letters);
            player.currentScreenHandler.sendContentUpdates();
            sync(player, state, Mail.Notice.NONE);
            return;
        }
    }

    // Preflight the entire attachment. Vanilla insertStack may partially insert or void overflow in creative.
    private static boolean insertReward(PlayerInventory inv, ItemStack reward) {
        int needed = reward.getCount();
        for (int i = 0; i < PlayerInventory.MAIN_SIZE; i++) {
            var stack = inv.getStack(i);
            if (stack.isEmpty()) needed -= reward.getMaxCount();
            else if (ItemStack.areItemsAndComponentsEqual(stack, reward)) needed -= stack.getMaxCount() - stack.getCount();
            if (needed <= 0) return inv.insertStack(reward.copy());
        }
        return false;
    }
}
