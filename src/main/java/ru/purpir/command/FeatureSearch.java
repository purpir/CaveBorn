package ru.purpir.command;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ChunkLevels;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.ChunkRandom;
import net.minecraft.util.math.random.Xoroshiro128PlusPlusRandom;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.feature.util.PlacedFeatureIndexer;
import net.minecraft.world.gen.placementmodifier.RarityFilterPlacementModifier;
import ru.purpir.Caveborn;
import ru.purpir.world.FeatureLocations;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Search outside the loaded area, with at most one outstanding chunk request per dimension. */
final class FeatureSearch {
    private static final ChunkTicketType TICKET = new ChunkTicketType(600, ChunkTicketType.FOR_LOADING);
    // Ticket radii are relative to FULL. Only request the earlier FEATURES status.
    private static final int TICKET_RADIUS = ChunkLevels.getLevelFromStatus(ChunkStatus.FULL)
        - ChunkLevels.getLevelFromStatus(ChunkStatus.FEATURES);
    private final ServerCommandSource source;
    private final ServerWorld world;
    private final Identifier id;
    private final Area area;
    private final Iterator<BlockPos.Mutable> spiral;
    private final List<Candidate> candidates = new ArrayList<>();
    private final ChunkRandom random = new ChunkRandom(new Xoroshiro128PlusPlusRandom(0L));
    private ChunkPos pending;

    record Area(BlockPos origin, int radius) {
        // The generating chunk owns the index, but its first block may lie in a neighbouring chunk.
        int chunkRadius() {
            return Math.ceilDiv(Math.min(radius, 2 * World.HORIZONTAL_LIMIT), 16) + 1;
        }

        boolean intersects(ChunkPos chunk) {
            double dx = origin.getX() - Math.clamp(origin.getX(), chunk.getStartX() - 16, chunk.getEndX() + 16);
            double dz = origin.getZ() - Math.clamp(origin.getZ(), chunk.getStartZ() - 16, chunk.getEndZ() + 16);
            return dx * dx + dz * dz <= (double) radius * radius;
        }

        BlockPos nearest(Chunk chunk, Identifier id, BlockPos best) {
            var pos = FeatureLocations.nearest(chunk, id, origin, best);
            return pos != null && origin.getSquaredDistance(pos) <= (double) radius * radius ? pos : null;
        }
    }

    static void initialize() {
        Registry.register(Registries.TICKET_TYPE, Identifier.of(Caveborn.MOD_ID, "feature_search"), TICKET);
    }

    FeatureSearch(ServerCommandSource source, Identifier id, Area area) {
        this.source = source;
        this.world = source.getWorld();
        this.id = id;
        this.area = area;
        var center = new ChunkPos(area.origin);
        spiral = BlockPos.iterateInSquare(new BlockPos(center.x, 0, center.z), area.chunkRadius(),
            Direction.EAST, Direction.SOUTH).iterator();

        var generator = world.getChunkManager().getChunkGenerator();
        var biomes = List.copyOf(generator.getBiomeSource().getBiomes());
        var placed = world.getRegistryManager().getOrThrow(RegistryKeys.PLACED_FEATURE).get(id);
        var configured = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE).get(id);
        var type = Registries.FEATURE.get(id);
        // Use the generator's step ordering, including biome modifications and data packs.
        var steps = PlacedFeatureIndexer.collectIndexedFeatures(biomes,
            biome -> generator.getGenerationSettings(biome).getFeatures(), true);
        boolean nested = placed != null && steps.stream().noneMatch(step -> step.features().contains(placed));
        for (int step = 0; step < steps.size(); step++) {
            var features = steps.get(step).features();
            for (int i = 0; i < features.size(); i++) {
                var feature = features.get(i);
                if (feature != placed && feature.getDecoratedFeatures().noneMatch(child ->
                    child == configured || child.feature() == type || nested && child == placed.feature().value())) {
                    continue;
                }
                Set<RegistryEntry<Biome>> allowed = new HashSet<>();
                for (var biome : biomes) {
                    var settings = generator.getGenerationSettings(biome).getFeatures();
                    if (step < settings.size() && settings.get(step).stream().anyMatch(entry -> entry.value() == feature)) {
                        allowed.add(biome);
                    }
                }
                var modifiers = feature.placementModifiers();
                var rarity = !modifiers.isEmpty() && modifiers.getFirst() instanceof RarityFilterPlacementModifier filter
                    ? filter : null;
                candidates.add(new Candidate(step, i, allowed, rarity,
                    new FeaturePlacementContext(world, generator, Optional.of(feature))));
            }
        }
    }

    boolean canGenerate() {
        return !candidates.isEmpty();
    }

    boolean tick() {
        var chunks = world.getChunkManager();
        if (source.getPlayer() != null && source.getPlayer().isDisconnected()) {
            release();
            return true;
        }
        if (pending != null) {
            var manager = chunks.chunkLoadingManager;
            var holder = manager.getCurrentChunkHolder(pending.toLong());
            Chunk chunk = null;
            if (holder != null) {
                var future = holder.load(ChunkStatus.FEATURES, manager);
                if (!future.isDone()) return false;
                chunk = future.join().orElse(null);
            }
            release();
            if (chunk != null && report(chunk)) return true;
        }
        long start = System.nanoTime();
        while (spiral.hasNext()) {
            if (System.nanoTime() - start > 2_000_000L) return false;
            var next = spiral.next();
            var pos = new ChunkPos(next.getX(), next.getZ());
            if (!area.intersects(pos) || !world.getWorldBorder().contains(pos)) continue;
            var holder = chunks.chunkLoadingManager.getCurrentChunkHolder(pos.toLong());
            if (holder != null) {
                var loaded = holder.getUncheckedOrNull(ChunkStatus.FEATURES);
                if (loaded != null) {
                    if (report(loaded)) return true;
                    continue;
                }
            }
            if (!possible(pos)) continue;
            pending = pos;
            chunks.addTicket(TICKET, pos, TICKET_RADIUS);
            return false;
        }
        failed();
        return true;
    }

    void failed() {
        release();
        source.sendError(Text.translatable("command.caveborn.feature.not_found", id.toString(), area.radius));
    }

    void release() {
        if (pending != null) world.getChunkManager().removeTicket(TICKET, pending, TICKET_RADIUS);
        pending = null;
    }

    private boolean report(Chunk chunk) {
        var pos = area.nearest(chunk, id, null);
        if (pos == null) return false;
        LocateFeatureCommand.found(source, id, area.origin, pos);
        return true;
    }

    private boolean possible(ChunkPos pos) {
        // These are only filters. Coordinates must come from a successful placement in the chunk.
        long seed = random.setPopulationSeed(world.getSeed(), pos.getStartX(), pos.getStartZ());
        for (var candidate : candidates) {
            if (candidate.rarity != null) {
                random.setDecoratorSeed(seed, candidate.index, candidate.step);
                if (candidate.rarity.getPositions(candidate.context, random, pos.getStartPos()).findAny().isEmpty()) continue;
            }
            int x = pos.x * 4 + 2, z = pos.z * 4 + 2;
            if (candidate.biomes.contains(world.getGeneratorStoredBiome(x, world.getSeaLevel() >> 2, z))) return true;
            for (int y = world.getBottomY() + 16; y <= world.getTopYInclusive(); y += 32) {
                if (candidate.biomes.contains(world.getGeneratorStoredBiome(x, y >> 2, z))) return true;
            }
        }
        return false;
    }

    private record Candidate(int step, int index, Set<RegistryEntry<Biome>> biomes,
                             RarityFilterPlacementModifier rarity, FeaturePlacementContext context) {}
}
