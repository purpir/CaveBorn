package ru.purpir.mixin;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.explosion.ExplosionImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.city.CityPlan;
import ru.purpir.city.MinersCity;
import ru.purpir.factory.AbandonedFactory;

import java.util.HashSet;
import java.util.List;

@Mixin(ExplosionImpl.class)
abstract class ExplosionImplMixin {
    @Shadow @Final private ServerWorld world;
    @Shadow @Final private Explosion.DestructionType destructionType;

    @Inject(method = "getBlocksToDestroy", at = @At("RETURN"))
    private void caveborn$protectBeforeBossSpawn(CallbackInfoReturnable<List<BlockPos>> result) {
        var blocks = result.getReturnValue();
        if (!destructionType.destroysBlocks() || blocks.isEmpty()) return;

        // A blast outside a wall can still reach it. Resolve each affected chunk and dungeon only once.
        var chunks = new LongOpenHashSet();
        var starts = new HashSet<StructureStart>();
        var accessor = world.getStructureAccessor();
        for (var pos : blocks) {
            if (chunks.add(ChunkPos.toLong(pos)) && accessor.hasStructureReferences(pos)) {
                starts.addAll(accessor.getStructureStarts(new ChunkPos(pos),
                    s -> s instanceof AbandonedFactory || s instanceof MinersCity));
            }
        }
        for (var start : starts) {
            var bounds = start.getBoundingBox();
            if (start.getStructure() instanceof AbandonedFactory) {
                if (blocks.stream().anyMatch(bounds::contains) && AbandonedFactory.blastProtected(world, bounds))
                    blocks.removeIf(bounds::contains);
            } else {
                var plan = new CityPlan(bounds);
                var warehouse = plan.warehouseBounds();
                if (blocks.stream().anyMatch(warehouse::contains) && plan.warehouseProtected(world))
                    blocks.removeIf(warehouse::contains);
            }
        }
    }
}
