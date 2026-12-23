package ru.purpir.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import ru.purpir.world.Wind;

import java.util.Locale;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

final class WindCommand {
    private static final String[] COMPASS = {
        "north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"
    };

    static LiteralArgumentBuilder<ServerCommandSource> build() {
        var set = literal("set");
        for (int i = 0; i < COMPASS.length; i++) {
            int bearing = i * 45;
            set.then(literal(COMPASS[i]).executes(ctx -> change(ctx.getSource(), bearing)));
        }
        set.then(argument("degrees", IntegerArgumentType.integer(0, 360))
            .executes(ctx -> change(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "degrees") % 360)));
        return literal("wind")
            .executes(ctx -> report(ctx.getSource()))
            .then(literal("get").executes(ctx -> report(ctx.getSource())))
            .then(literal("speed").executes(ctx -> report(ctx.getSource())))
            .then(literal("strength").executes(ctx -> report(ctx.getSource()))
                .then(argument("multiplier", FloatArgumentType.floatArg(0, Wind.MAX_MULTIPLIER))
                    .executes(ctx -> {
                        Wind.setMultiplier(ctx.getSource().getServer().getOverworld(),
                            FloatArgumentType.getFloat(ctx, "multiplier"));
                        return report(ctx.getSource());
                    })))
            .then(literal("stop").executes(ctx -> change(ctx.getSource(), Wind.STOP)))
            .then(literal("auto").executes(ctx -> change(ctx.getSource(), Wind.AUTO)))
            .then(set);
    }

    private static int change(ServerCommandSource source, int setting) {
        Wind.set(source.getServer().getOverworld(), setting);
        if (setting == Wind.AUTO) Wind.setMultiplier(source.getServer().getOverworld(), 1);
        return report(source);
    }

    private static int report(ServerCommandSource source) {
        var world = source.getServer().getOverworld();
        int setting = Wind.setting(world);
        if (setting == Wind.STOP) {
            source.sendFeedback(() -> Text.translatable("command.caveborn.wind.stopped"), false);
        } else {
            Wind outdoor = Wind.openAir(world, false);
            var entity = source.getEntity();
            Wind local = entity == null ? outdoor : Wind.at(source.getWorld(),
                source.getPosition().add(0, entity.getEyeHeight(entity.getPose()), 0));
            int bearing = outdoor.bearing();
            String name = COMPASS[((bearing + 22) / 45) % COMPASS.length];
            String mode = setting == Wind.AUTO ? "auto" : "fixed";
            source.sendFeedback(() -> Text.translatable("command.caveborn.wind." + mode,
                Text.translatable("command.caveborn.wind." + name), bearing,
                String.format(Locale.ROOT, "%.1f", local.speed()), Wind.multiplier(world)), false);
        }
        return 1;
    }
}
