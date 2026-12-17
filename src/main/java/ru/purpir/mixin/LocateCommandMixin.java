package ru.purpir.mixin;

import net.minecraft.command.argument.RegistryEntryPredicateArgumentType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.command.LocateCommand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ru.purpir.world.ModBiomes;

import java.util.function.Predicate;

@Mixin(LocateCommand.class)
public abstract class LocateCommandMixin {
    // Vanilla samples every 64 blocks from the caller's Y and can skip the entire
    // 48-block layer. Shift only the search origin, keeping the caller for distance.
    @ModifyArg(method = "executeLocateBiome", index = 1, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/world/ServerWorld;locateBiome(Ljava/util/function/Predicate;Lnet/minecraft/util/math/BlockPos;III)Lcom/mojang/datafixers/util/Pair;"))
    private static BlockPos caveborn$locateLabyrinths(Predicate<RegistryEntry<Biome>> predicate,
            BlockPos origin, int radius, int horizontalStep, int verticalStep) {
        if (origin.getY() >= ModBiomes.LABYRINTH_MIN_Y && origin.getY() <= ModBiomes.LABYRINTH_MAX_Y) {
            return origin;
        }
        if (predicate instanceof RegistryEntryPredicateArgumentType.EntryPredicate<?> target
                && target.getEntry().left().map(RegistryEntry.Reference::registryKey)
                        .filter(ModBiomes.DEEP_CAVE_LABYRINTHS::equals).isPresent()) {
            return origin.withY((ModBiomes.LABYRINTH_MIN_Y + ModBiomes.LABYRINTH_MAX_Y) / 2);
        }
        return origin;
    }
}
