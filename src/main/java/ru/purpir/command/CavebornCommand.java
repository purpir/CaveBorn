package ru.purpir.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import ru.purpir.config.SolarAbilityConfig;
import ru.purpir.network.ModPackets;

public class CavebornCommand {
    
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(
            CommandManager.literal("caveborn")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("hplog")
                    .then(CommandManager.literal("on").executes(ctx -> hpLog(ctx.getSource(), true)))
                    .then(CommandManager.literal("off").executes(ctx -> hpLog(ctx.getSource(), false))))
                .then(CommandManager.literal("reload")
                    .executes(CavebornCommand::reloadConfig)
                )
        );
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
