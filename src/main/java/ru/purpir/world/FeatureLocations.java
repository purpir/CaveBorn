package ru.purpir.world;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.PlacedFeature;
import ru.purpir.Caveborn;

import java.util.HashMap;
import java.util.Map;

/** One recorder per generation region. Only the center chunk owns the resulting positions. */
public final class FeatureLocations {
    private static final Codec<LongArrayList> POSITIONS = Codec.LONG_STREAM.xmap(
        stream -> new LongArrayList(stream.toArray()), LongArrayList::longStream);
    private static final AttachmentType<Map<Identifier, LongArrayList>> INDEX = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "feature_locations"),
        builder -> builder.persistent(Codec.unboundedMap(Identifier.CODEC, POSITIONS)));

    public interface Region {
        FeatureLocations caveborn$locations();
    }

    public static void initialize() {}

    private final Chunk chunk;
    private final Map<Identifier, LongArrayList> entries = new HashMap<>();
    private PlacedFeature placed;
    private BlockPos firstBlock;

    public FeatureLocations(Chunk chunk) {
        this.chunk = chunk;
    }

    public PlacedFeature swapPlaced(PlacedFeature next) {
        PlacedFeature previous = placed;
        placed = next;
        return previous;
    }

    public BlockPos begin() {
        BlockPos previous = firstBlock;
        firstBlock = null;
        return previous;
    }

    public void block(BlockPos pos) {
        if (firstBlock == null) firstBlock = pos.toImmutable();
    }

    public void finish(ChunkRegion region, ConfiguredFeature<?, ?> configured, BlockPos previous, boolean success) {
        // A selector or patch inherits the first successful child's position.
        BlockPos position = firstBlock;
        if (previous != null || !success) firstBlock = previous;
        // Some features (e.g. End spikes) return true even in chunks where they did nothing.
        if (!success || position == null) return;
        var registries = region.getRegistryManager();
        Identifier configId = registries.getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getId(configured);
        Identifier placedId = placed != null && placed.feature().value() == configured
            ? registries.getOrThrow(RegistryKeys.PLACED_FEATURE).getId(placed) : null;
        Identifier typeId = Registries.FEATURE.getId(configured.feature());
        long packed = position.asLong();
        if (entries.isEmpty()) chunk.setAttached(INDEX, entries);
        add(configId, packed);
        if (placedId != null && !placedId.equals(configId)) add(placedId, packed);
        if (typeId != null && !typeId.equals(configId) && !typeId.equals(placedId)) add(typeId, packed);
    }

    private void add(Identifier id, long packed) {
        if (id != null) entries.computeIfAbsent(id, key -> new LongArrayList(2)).add(packed);
    }

    public static BlockPos nearest(Chunk chunk, Identifier id, BlockPos origin, BlockPos best) {
        var index = chunk.getAttached(INDEX);
        var positions = index == null ? null : index.get(id);
        if (positions == null) return best;
        double distance = best == null ? Double.MAX_VALUE : origin.getSquaredDistance(best);
        for (int i = 0; i < positions.size(); i++) {
            BlockPos pos = BlockPos.fromLong(positions.getLong(i));
            double candidate = origin.getSquaredDistance(pos);
            if (candidate < distance) {
                best = pos;
                distance = candidate;
            }
        }
        return best;
    }
}
