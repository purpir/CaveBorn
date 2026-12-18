package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.GameRules;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.block.ModBlocks;
import ru.purpir.item.ModItems;
import ru.purpir.multiblock.MultiblockManager;
import ru.purpir.multiblock.MultiblockStructure;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mixin(Block.class)
public class BlockMixin {
    @Unique
    private static final ThreadLocal<Boolean> isMultiblockBreaking = ThreadLocal.withInitial(() -> false);
    @Unique
    private static final Map<BlockPos, Long> caveborn$suppressedDropPositions = new ConcurrentHashMap<>();

    @Inject(method = "onBreak", at = @At("HEAD"), cancellable = true)
    private void onBlockBreak(World world, BlockPos pos, BlockState state, PlayerEntity player,
                              CallbackInfoReturnable<BlockState> cir) {
        if (world.isClient()) {
            return;
        }

        MultiblockManager manager = MultiblockManager.getInstance();
        if (!manager.isPartOfStructure(pos) || isMultiblockBreaking.get()) {
            return;
        }

        // Если структуру уже разобрали или её часть заменили другим блоком,
        // старая запись не должна превращать новый блок в часть мультиблока.
        if (!manager.matchesRegisteredBlock(pos, state)) {
            MultiblockStructure staleStructure = manager.getStructureAt(pos);
            if (staleStructure != null) {
                manager.unregisterStructure(staleStructure.getOrigin());
            }
            return;
        }

        isMultiblockBreaking.set(true);
        try {
            BlockPos origin = manager.getOriginPos(pos);
            if (origin == null) {
                return;
            }

            MultiblockStructure structure = manager.getStructureByOrigin(origin);
            if (structure == null) {
                return;
            }

            boolean eventAltar = ru.purpir.eventaltar.EventAltarHandler.isEventAltarOrigin(world, origin);
            if (eventAltar) {
                // Алтарь не должен разрушаться целиком: после поломки одной
                // детали остальные блоки остаются в мире обычными блоками.
                // Возвращаем управление ванильному разрушению, чтобы выпал
                // только блок, по которому ударил игрок.
                manager.unregisterStructure(origin);
                ru.purpir.eventaltar.EventAltarHandler.forgetAltar(world, origin);
                cir.setReturnValue(state);
                return;
            }

            for (BlockPos relativePos : structure.getBlocks().keySet()) {
                world.removeBlock(structure.getAbsolutePos(relativePos), false);
            }

            manager.unregisterStructure(origin);

            if (!player.isCreative()) {
                ItemStack itemStack = caveborn$getMultiblockDrop(world, origin, state);
                if (!itemStack.isEmpty()) {
                    ItemEntity itemEntity = new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, itemStack);
                    world.spawnEntity(itemEntity);
                }
            }

            cir.setReturnValue(state);
        } finally {
            isMultiblockBreaking.set(false);
        }
    }

    @Unique
    private void caveborn$suppressStructureDrops(World world, MultiblockStructure structure) {
        long time = world.getTime();
        for (BlockPos relativePos : structure.getBlocks().keySet()) {
            caveborn$suppressedDropPositions.put(structure.getAbsolutePos(relativePos), time);
        }
    }

    @Unique
    private ItemStack caveborn$getMultiblockDrop(World world, BlockPos origin, BlockState state) {
        if (state.isOf(ModBlocks.CRUSHER)) {
            return new ItemStack(ModBlocks.CRUSHER);
        }

        if (ru.purpir.eventaltar.EventAltarHandler.isEventAltarOrigin(world, origin)) {
            return ItemStack.EMPTY;
        }

        return new ItemStack(ModBlocks.EXAMPLE_MULTIBLOCK);
    }

    // Intercept the rolled loot only. Vanilla still runs onStacksDropped for XP.
    @ModifyExpressionValue(
        method = "dropStacks(Lnet/minecraft/block/BlockState;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/entity/BlockEntity;Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getDroppedStacks(Lnet/minecraft/block/BlockState;Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/entity/BlockEntity;Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;)Ljava/util/List;"))
    private static List<ItemStack> caveborn$collectLoot(List<ItemStack> loot, BlockState state, World world,
            BlockPos pos, BlockEntity blockEntity, Entity entity, ItemStack tool) {
        if (tool.isOf(ModItems.VACUUMITE_PICKAXE) && entity instanceof PlayerEntity player
                && world instanceof ServerWorld server && server.getGameRules().getBoolean(GameRules.DO_TILE_DROPS)) {
            loot.forEach(player.getInventory()::offerOrDrop);
            return List.of();
        }
        return loot;
    }

    @Inject(method = "dropStacks(Lnet/minecraft/block/BlockState;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/entity/BlockEntity;Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private static void cancelDropStacks(BlockState state, World world, BlockPos pos, BlockEntity blockEntity, Entity entity, ItemStack tool, CallbackInfo ci) {
        if (isMultiblockBreaking.get()) {
            ci.cancel();
            return;
        }

        Long suppressedAt = caveborn$suppressedDropPositions.remove(pos);
        if (suppressedAt != null && world.getTime() - suppressedAt <= 5) {
            ci.cancel();
        }
    }
}
