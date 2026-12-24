package ru.purpir.mixin;

import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.world.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.stream.Stream;

@Mixin(ServerChunkLoadingManager.class)
public interface FeatureChunkAccess {
    // forEachChunk skips chunks that already have a feature index but are not yet ticking.
    @Invoker("getChunkHolders")
    Stream<ChunkHolder> caveborn$getChunkHolders(ChunkStatus status);
}
