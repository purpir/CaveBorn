package ru.purpir.world;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.test.TestContext;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkGenerationSteps;
import net.minecraft.world.chunk.ChunkStatus;
import ru.purpir.block.MapleBlocks;
import ru.purpir.block.ModBlocks;

public class LocateFeatureTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    @GameTest
    public void commandTree(TestContext context) {
        var source = context.getWorld().getServer().getCommandSource();
        var dispatcher = source.getDispatcher();
        var locate = dispatcher.getRoot().getChild("locate");
        check(!locate.canUse(source.withLevel(1)), "Locate permission changed");
        for (String name : new String[]{"structure", "biome", "poi", "feature"}) {
            check(locate.getChild(name) != null, "Missing /locate " + name);
        }
        var suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("locate feature ", source))
            .join().getList().stream().map(suggestion -> suggestion.getText()).toList();
        for (String id : new String[]{"minecraft:ore_diamond_large", "minecraft:ore", "caveborn:river_bridge",
                "caveborn:maple_tree", "caveborn:crystal_growth"}) {
            check(suggestions.contains(id), "Missing suggestion " + id);
        }
        for (String value : new String[]{"0", "-1", "1.5"}) {
            var parsed = dispatcher.parse("locate feature caveborn:river_bridge " + value, source);
            check(parsed.getReader().canRead(), "Invalid radius accepted: " + value);
        }
        try {
            dispatcher.execute("locate feature caveborn:invalid_feature", source);
            throw new IllegalStateException("Unknown feature accepted");
        } catch (CommandSyntaxException expected) {
            check(expected.getRawMessage() instanceof Text message
                && message.getContent() instanceof TranslatableTextContent content
                && content.getKey().equals("command.caveborn.feature.unknown"), "Wrong error");
        }
        context.complete();
    }

    @GameTest
    public void vanillaOre(TestContext context) {
        var world = context.getWorld().getServer().getWorld(World.NETHER);
        var origin = new BlockPos(8, 48, 8);
        var chunk = world.getChunk(origin);
        var pos = FeatureLocations.nearest(chunk, Identifier.ofVanilla("ore_quartz"), origin, null);
        check(pos != null && world.getBlockState(pos).isOf(Blocks.NETHER_QUARTZ_ORE), "Missing quartz vein");
        var output = new Output();
        var source = world.getServer().getCommandSource().withWorld(world).withOutput(output).withPosition(pos.up(3).toCenterPos());
        int distance = execute(source, "ore_quartz");
        check(output.pos != null && distance <= 3, "Wrong distance to quartz");
        output.pos = null;
        var high = source.withPosition(pos.up(2000).toCenterPos());
        check(execute(high, "ore_quartz") == 1 && output.pos == null && output.radius == 1600,
            "Default radius did not exclude distant quartz");
        check(execute(high, "stop") == 1, "Could not cancel search");
        check(execute(high, "ore_quartz 1") == 1 && output.pos == null && output.radius == 1,
            "Small radius ignored");
        check(execute(high, "stop") == 1, "Could not cancel second search");
        check(execute(source, "caveborn:bronze_ore") == 0, "End ore should not generate in the Nether");
        context.complete();
    }

    @GameTest
    public void nestedFeature(TestContext context) {
        var world = context.getWorld();
        var pos = new ChunkPos(context.getAbsolutePos(new BlockPos(0, 0, -96))).getCenterAtY(64);
        var center = world.getChunk(pos);
        var region = new ChunkRegion(world, null, ChunkGenerationSteps.GENERATION.get(ChunkStatus.FEATURES), center) {
            @Override
            public Chunk getChunk(int x, int z, ChunkStatus status, boolean create) {
                return world.getChunk(x, z);
            }
        };
        world.setBlockState(pos.down(), Blocks.GRASS_BLOCK.getDefaultState());
        var features = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        var generator = world.getChunkManager().getChunkGenerator();
        var maples = features.get(ModConfiguredFeatures.MAPLE_KEY);
        check(maples.generate(region, generator, Random.create(1L), pos),
            "Maple selector failed");
        check(world.getBlockState(pos).isOf(MapleBlocks.LOG), "Missing trunk");
        var result = FeatureLocations.nearest(center, Identifier.of("caveborn", "maple"), pos, null);
        check(result != null && result.isWithinDistance(pos, 1.1), "Selector did not inherit tree placement");
        check(result.equals(FeatureLocations.nearest(center, Identifier.ofVanilla("tree"), pos, null)),
            "Missing nested tree");
        var output = new Output();
        var source = world.getServer().getCommandSource().withWorld(world).withOutput(output);
        check(execute(source.withPosition(result.west(1600).toCenterPos()), "caveborn:maple") == 1600
            && result.equals(output.pos), "Default radius boundary");
        output.pos = null;
        var distant = source.withPosition(result.west(6000).north(8000).toCenterPos());
        check(execute(distant, "caveborn:maple 10000") == 10000 && result.equals(output.pos),
            "Custom radius boundary");
        output.pos = null;
        execute(distant, "caveborn:maple 9999");
        check(output.pos == null, "Accepted a block outside the radius");
        if (output.radius != 0) execute(distant, "stop");
        var spike = Identifier.ofVanilla("end_spike");
        check(features.get(spike).generate(region, generator, Random.create(1L), pos),
            "End spike generator should succeed without placing blocks away from the island");
        check(FeatureLocations.nearest(center, spike, pos, null) == null, "Recorded a nonexistent End spike");
        context.complete();
    }

    @GameTest(maxTicks = 2000)
    public void searchUnloadedEnd(TestContext context) {
        var world = context.getWorld().getServer().getWorld(World.END);
        var output = new Output();
        var source = world.getServer().getCommandSource().withWorld(world).withOutput(output)
            .withPosition(new BlockPos(8, 48, 8).toCenterPos());
        execute(source, "caveborn:bronze_ore");
        context.runAtEveryTick(() -> {
            if (output.pos == null) return;
            check(world.getBlockState(output.pos).isOf(ModBlocks.BRONZE_ORE), "Coordinates missed bronze ore");
            context.complete();
        });
    }

    private static int execute(ServerCommandSource source, String id) {
        try {
            return source.getDispatcher().execute("locate feature " + id, source);
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Output implements CommandOutput {
        BlockPos pos;
        int radius;

        @Override public boolean shouldReceiveFeedback() { return true; }
        @Override public boolean shouldTrackOutput() { return true; }
        @Override public boolean shouldBroadcastConsoleToOps() { return false; }

        @Override
        public void sendMessage(Text message) {
            if (!(message.getContent() instanceof TranslatableTextContent content)) return;
            if (content.getKey().equals("command.caveborn.feature.searching")) {
                radius = (int) content.getArgs()[1];
            }
            if (!content.getKey().equals("command.caveborn.feature.found")) return;
            var coordinates = (Text) content.getArgs()[1];
            var command = ((ClickEvent.SuggestCommand) coordinates.getStyle().getClickEvent()).command().split(" ");
            pos = new BlockPos(Integer.parseInt(command[2]), Integer.parseInt(command[3]), Integer.parseInt(command[4]));
        }
    }
}
