package ru.purpir.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import ru.purpir.ability.MaceAbility;
import ru.purpir.component.ModComponents;
import ru.purpir.config.SolarAbilityConfig;
import ru.purpir.event.BloodMoon;
import ru.purpir.event.SolarArmor;
import ru.purpir.event.SolarTridentHandler;
import ru.purpir.event.SolarZincKnifeHandler;
import ru.purpir.event.TimeStop;
import ru.purpir.event.VacuumiteSwordHandler;
import ru.purpir.item.ModItems;
import ru.purpir.network.ModPackets;

public class CavebornCommand {
    
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(
            CommandManager.literal("caveborn")
                .requires(source -> source.hasPermissionLevel(2))
                .then(WindCommand.build())
                .then(CommandManager.literal("bloodmoon")
                    .executes(ctx -> bloodMoon(ctx.getSource())))
                .then(CommandManager.literal("clearcooldown")
                    .executes(ctx -> clearCooldown(ctx.getSource())))
                .then(CommandManager.literal("hplog")
                    .then(CommandManager.literal("on").executes(ctx -> hpLog(ctx.getSource(), true)))
                    .then(CommandManager.literal("off").executes(ctx -> hpLog(ctx.getSource(), false))))
                .then(CommandManager.literal("reload")
                    .executes(CavebornCommand::reloadConfig)
                )
        );
    }
    
    private static int bloodMoon(ServerCommandSource source) {
        var world = source.getServer().getOverworld();
        if (!BloodMoon.start(world)) {
            source.sendFeedback(() -> Text.translatable("command.caveborn.bloodmoon.active"), false);
            return 0;
        }
        // Players in the Overworld already receive the regular moonrise announcement.
        if (source.getPlayer() == null || source.getPlayer().getEntityWorld() != world) {
            source.sendFeedback(() -> Text.translatable("command.caveborn.bloodmoon.started"), false);
        }
        return 1;
    }

    private static int clearCooldown(ServerCommandSource source) throws CommandSyntaxException {
        var player = source.getPlayerOrThrow();
        var cooldowns = player.getItemCooldownManager();
        // These timers belong to the caster even if the item is thrown, consumed or put away.
        SolarArmor.clearCooldowns(player);
        TimeStop.clearCooldown(player);
        ru.purpir.event.SolarHornAbility.clearCooldown(player);
        ru.purpir.event.SolarArsenal.clearCooldowns(player);
        SolarTridentHandler.clearCooldown(player);
        MaceAbility.clearCooldowns(player);
        SolarZincKnifeHandler.clearCooldown(player);
        clearGroup(cooldowns, Items.CLOCK.getDefaultStack());
        clearGroup(cooldowns, ModItems.CRYSTAL_DUST.getDefaultStack());
        clearGroup(cooldowns, ModItems.RUSTED_MINER_KEY.getDefaultStack());

        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!stack.getOrDefault(ModComponents.SOLAR_INFUSED, false)) continue;
            stack.remove(ModComponents.ABILITY_COOLDOWN);
            clearGroup(cooldowns, stack);
            // The magnet's durability bar represents its remaining recharge time.
            if (stack.isOf(ModItems.VACUUMITE_MAGNET)) stack.setDamage(0);
            if (stack.isOf(ModItems.VACUUMITE_SWORD)) VacuumiteSwordHandler.clearCooldown(player);
        }
        source.sendFeedback(() -> Text.translatable("command.caveborn.clearcooldown.success")
            .formatted(Formatting.GREEN), false);
        return 1;
    }

    private static void clearGroup(ItemCooldownManager cooldowns, ItemStack stack) {
        if (cooldowns.isCoolingDown(stack)) cooldowns.remove(cooldowns.getGroup(stack));
    }

    private static int hpLog(ServerCommandSource source, boolean enabled) throws CommandSyntaxException {
        ServerPlayNetworking.send(source.getPlayerOrThrow(), new ModPackets.HpLogPayload(enabled));
        source.sendFeedback(() -> Text.translatable(enabled ? "command.caveborn.hplog.on" : "command.caveborn.hplog.off"), false);
        return 1;
    }

    private static int reloadConfig(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        
        try {
            SolarAbilityConfig.reload();
            source.sendFeedback(
                () -> Text.translatable("command.caveborn.reload.success")
                    .formatted(Formatting.GREEN),
                true
            );
            return 1;
        } catch (Exception e) {
            source.sendError(
                Text.translatable("command.caveborn.reload.failed")
                    .formatted(Formatting.RED)
            );
            return 0;
        }
    }
}
