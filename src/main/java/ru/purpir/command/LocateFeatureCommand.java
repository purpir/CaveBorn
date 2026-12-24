package ru.purpir.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Text;
import net.minecraft.text.Texts;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.ChunkStatus;
import ru.purpir.Caveborn;
import ru.purpir.mixin.FeatureChunkAccess;
import ru.purpir.world.FeatureLocations;

import java.util.stream.Stream;

public final class LocateFeatureCommand {
    private static final int DEFAULT_RADIUS = 1600;
    private static final AttachmentType<FeatureSearch> SEARCH = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "feature_search"));
    private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
        id -> Text.translatable("command.caveborn.feature.unknown", id));

    public static void initialize() {
        // Register the persistent attachment before the first chunk is deserialized.
        FeatureLocations.initialize();
        FeatureSearch.initialize();
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            FeatureSearch search = world.getAttached(SEARCH);
            if (search == null) return;
            try {
                if (search.tick()) world.removeAttached(SEARCH);
            } catch (RuntimeException error) {
                world.removeAttached(SEARCH);
                Caveborn.LOGGER.error("Feature search failed", error);
                search.failed();
            }
        });
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("locate")
            .requires(source -> source.hasPermissionLevel(2))
            .then(CommandManager.literal("feature")
                .then(CommandManager.literal("stop").executes(context -> stop(context.getSource())))
                .then(CommandManager.argument("feature", IdentifierArgumentType.identifier())
                    .suggests((context, builder) -> CommandSource.suggestIdentifiers(
                        ids(context.getSource().getRegistryManager()), builder))
                    .executes(context -> locate(context.getSource(),
                        IdentifierArgumentType.getIdentifier(context, "feature"), DEFAULT_RADIUS))
                    .then(CommandManager.argument("radius", IntegerArgumentType.integer(1))
                        .executes(context -> locate(context.getSource(),
                            IdentifierArgumentType.getIdentifier(context, "feature"),
                            IntegerArgumentType.getInteger(context, "radius")))))));
    }

    private static Stream<Identifier> ids(DynamicRegistryManager registries) {
        return Stream.of(registries.getOrThrow(RegistryKeys.PLACED_FEATURE).getIds(),
                         registries.getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getIds(),
                         Registries.FEATURE.getIds())
            .flatMap(collection -> collection.stream()).distinct();
    }

    private static int stop(ServerCommandSource source) {
        var search = source.getWorld().removeAttached(SEARCH);
        if (search == null) {
            source.sendError(Text.translatable("command.caveborn.feature.idle"));
            return 0;
        }
        search.release();
        source.sendFeedback(() -> Text.translatable("command.caveborn.feature.stopped"), true);
        return 1;
    }

    private static int locate(ServerCommandSource source, Identifier id, int radius) throws CommandSyntaxException {
        if (ids(source.getRegistryManager()).noneMatch(id::equals)) throw UNKNOWN.create(id.toString());
        var world = source.getWorld();
        BlockPos origin = BlockPos.ofFloored(source.getPosition());
        var area = new FeatureSearch.Area(origin, radius);
        // Keep /execute store synchronous for loaded chunks without scanning a radius-sized square.
        BlockPos best = null;
        var manager = (FeatureChunkAccess) world.getChunkManager().chunkLoadingManager;
        var holders = manager.caveborn$getChunkHolders(ChunkStatus.FEATURES).iterator();
        while (holders.hasNext()) {
            var holder = holders.next();
            if (!area.intersects(holder.getPos())) continue;
            var chunk = holder.getUncheckedOrNull(ChunkStatus.FEATURES);
            if (chunk != null) best = area.nearest(chunk, id, best);
        }
        if (best != null) return found(source, id, origin, best);
        if (world.hasAttached(SEARCH)) {
            source.sendError(Text.translatable("command.caveborn.feature.busy"));
            return 0;
        }
        FeatureSearch search = new FeatureSearch(source, id, area);
        if (!search.canGenerate()) {
            source.sendError(Text.translatable("command.caveborn.feature.unavailable", id.toString()));
            return 0;
        }
        world.setAttached(SEARCH, search);
        source.sendFeedback(() -> Text.translatable("command.caveborn.feature.searching", id.toString(), radius), false);
        return 1;
    }

    static int found(ServerCommandSource source, Identifier id, BlockPos origin, BlockPos pos) {
        int distance = (int) Math.sqrt(origin.getSquaredDistance(pos));
        var coordinates = Texts.bracketed(Text.translatable("chat.coordinates", pos.getX(), pos.getY(), pos.getZ()))
            .styled(style -> style.withColor(Formatting.GREEN)
                .withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + pos.getX() + " " + pos.getY() + " " + pos.getZ()))
                .withHoverEvent(new HoverEvent.ShowText(Text.translatable("chat.coordinates.tooltip"))));
        source.sendFeedback(() -> Text.translatable("command.caveborn.feature.found", id.toString(), coordinates, distance), false);
        return distance;
    }
}
