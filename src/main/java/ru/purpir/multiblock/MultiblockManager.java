package ru.purpir.multiblock;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Менеджер для управления мультиблочными структурами.
 * Позволяет регистрировать, создавать и отслеживать мультиструктуры.
 */
public class MultiblockManager {
    private final Map<BlockPos, MultiblockStructure> blockToStructure = new HashMap<>();
    private final Map<BlockPos, MultiblockStructure> structures = new HashMap<>();
    private final Runnable dirty;

    MultiblockManager(Runnable dirty) {
        this.dirty = dirty;
    }

    public static MultiblockManager getInstance(World world) {
        if (!(world instanceof ServerWorld server)) throw new IllegalArgumentException("Server world required");
        return MultiblockSavedData.get(server).manager;
    }

    public void registerStructure(MultiblockStructure structure) {
        index(structure);
        dirty.run();
    }

    void index(MultiblockStructure structure) {
        unindex(structures.get(structure.getOrigin()));
        for (var relative : structure.getBlocks().keySet()) {
            unindex(blockToStructure.get(structure.getAbsolutePos(relative)));
        }
        structures.put(structure.getOrigin(), structure);
        for (var relative : structure.getBlocks().keySet()) {
            blockToStructure.put(structure.getAbsolutePos(relative), structure);
        }
    }

    private void unindex(MultiblockStructure old) {
        if (old == null) return;
        structures.remove(old.getOrigin());
        for (var relative : old.getBlocks().keySet()) {
            blockToStructure.remove(old.getAbsolutePos(relative), old);
        }
    }

    public void unregisterStructure(BlockPos origin) {
        if (structures.containsKey(origin)) {
            unindex(structures.get(origin));
            dirty.run();
        }
    }

    /**
     * Получить структуру по позиции любого её блока.
     * 
     * @param pos Позиция блока
     * @return Структура или null
     */
    @Nullable
    public MultiblockStructure getStructureAt(BlockPos pos) {
        return blockToStructure.get(pos);
    }
    
    /**
     * Получить структуру по origin позиции.
     * 
     * @param origin Origin позиция
     * @return Структура или null
     */
    @Nullable
    public MultiblockStructure getStructureByOrigin(BlockPos origin) {
        return structures.get(origin);
    }
    
    /**
     * Получить origin позицию для блока.
     * 
     * @param pos Позиция блока
     * @return Origin позиция или null
     */
    @Nullable
    public BlockPos getOriginPos(BlockPos pos) {
        MultiblockStructure structure = getStructureAt(pos);
        return structure != null ? structure.getOrigin() : null;
    }
    
    /**
     * Получить VoxelShape для структуры, содержащей данный блок.
     * 
     * @param pos Позиция блока
     * @return VoxelShape или null
     */
    @Nullable
    public VoxelShape getOutlineShape(BlockPos pos) {
        MultiblockStructure structure = getStructureAt(pos);
        return structure != null ? structure.getOutlineShape() : null;
    }
    
    /**
     * Проверить, является ли блок частью мультиструктуры.
     * 
     * @param pos Позиция блока
     * @return true, если блок является частью структуры
     */
    public boolean isPartOfStructure(BlockPos pos) {
        return blockToStructure.containsKey(pos);
    }

    /**
     * Проверить, что блок на позиции всё ещё соответствует зарегистрированной
     * части структуры. Это защищает от устаревших записей после замены блока.
     */
    public boolean matchesRegisteredBlock(BlockPos pos, BlockState state) {
        MultiblockStructure structure = getStructureAt(pos);
        if (structure == null) {
            return false;
        }

        BlockState registeredState = structure.getBlockState(structure.getRelativePos(pos));
        return registeredState != null && registeredState.getBlock() == state.getBlock();
    }
    
    /**
     * Проверить, является ли блок origin'ом структуры.
     * 
     * @param pos Позиция блока
     * @return true, если это origin
     */
    public boolean isOrigin(BlockPos pos) {
        return structures.containsKey(pos);
    }
    
    /**
     * Создать новую структуру.
     * 
     * @param origin Origin позиция
     * @return Новая структура
     */
    public MultiblockStructure createStructure(BlockPos origin) {
        return new MultiblockStructure(origin);
    }
    
    /**
     * Получить все зарегистрированные структуры.
     */
    public Collection<MultiblockStructure> getAllStructures() {
        return Collections.unmodifiableCollection(structures.values());
    }
}
