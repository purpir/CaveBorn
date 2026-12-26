package ru.purpir.multiblock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

import java.util.List;

public final class MultiblockSavedData extends PersistentState {
    final MultiblockManager manager = new MultiblockManager(this::markDirty);

    private record SavedStructure(BlockPos origin, List<BlockPos> positions, List<BlockState> states) {
        static final Codec<SavedStructure> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("origin").forGetter(SavedStructure::origin),
            BlockPos.CODEC.listOf().fieldOf("blocks").forGetter(SavedStructure::positions),
            BlockState.CODEC.listOf().optionalFieldOf("states", List.of()).forGetter(SavedStructure::states)
        ).apply(i, SavedStructure::new));

        static SavedStructure of(MultiblockStructure structure) {
            var positions = List.copyOf(structure.getBlocks().keySet());
            return new SavedStructure(structure.getOrigin(), positions,
                positions.stream().map(structure::getBlockState).toList());
        }
    }

    public static final Codec<MultiblockSavedData> CODEC = SavedStructure.CODEC.listOf()
        .fieldOf("structures").codec().xmap(MultiblockSavedData::new,
            data -> data.manager.getAllStructures().stream().map(SavedStructure::of).toList());
    public static final PersistentStateType<MultiblockSavedData> TYPE = new PersistentStateType<>(
        "caveborn_multiblocks", context -> new MultiblockSavedData(List.of()), context -> CODEC, null);

    private MultiblockSavedData(List<SavedStructure> saved) {
        for (var entry : saved) {
            // Legacy position-only entries mixed dimensions. Never infer ownership of arbitrary
            // blocks from them. Crushers resolve from their parts and altars from their pattern.
            if (!entry.positions.contains(BlockPos.ORIGIN) || entry.positions.size() != entry.states.size()) continue;
            var structure = new MultiblockStructure(entry.origin);
            for (int i = 0; i < entry.positions.size(); i++) {
                structure.addBlock(entry.positions.get(i), entry.states.get(i));
            }
            manager.index(structure);
        }
    }

    public static MultiblockSavedData get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(TYPE);
    }
}
