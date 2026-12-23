package ru.purpir.client.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.ObjectAllocator;
import net.minecraft.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.purpir.client.render.TimeStopRenderer;
import ru.purpir.client.render.Sandstorm;
import ru.purpir.event.TimeStop;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.OutlineRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.multiblock.IMultiblock;
import ru.purpir.multiblock.MultiblockManager;
import ru.purpir.eventaltar.EventAltarHandler;

/**
 * Миксин для кастомного рендера outline мультиблоков.
 * Позволяет рисовать единый хитбокс для блоков, занимающих несколько позиций.
 */
@Mixin(WorldRenderer.class)
public class WorldRendererMixin {
    @Unique private final TimeStopRenderer caveborn$timeStop = new TimeStopRenderer();

    @Inject(method = "setWorld", at = @At("HEAD"))
    private void caveborn$clearTimeStop(CallbackInfo ci) {
        Sandstorm.clear();
        caveborn$timeStop.clear();
    }

    @ModifyVariable(method = "getAndUpdateRenderState", at = @At("HEAD"), argsOnly = true)
    private float caveborn$pauseAnimation(float progress, Entity entity, float delta) {
        return TimeStop.frozen(entity) ? 1f : progress;
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void caveborn$distortTime(ObjectAllocator pool, RenderTickCounter ticks, boolean outline,
            Camera camera, Matrix4f view, Matrix4f projection, Matrix4f culling, GpuBufferSlice fog,
            Vector4f fogColor, boolean sky, CallbackInfo ci) {
        float delta = ticks.getTickProgress(false);
        Sandstorm.render(camera, view, projection, delta);
        caveborn$timeStop.render(pool, camera.getPos(), view, projection, delta);
    }

    @Unique
    private static BlockPos lastMultiblockOrigin = null;

    /**
     * Перехватывает рисование outline блока.
     * Для мультиблоков переопределяет форму и предотвращает дублирование.
     */
    @Inject(method = "drawBlockOutline", at = @At("HEAD"), cancellable = true)
    private void onDrawBlockOutline(MatrixStack matrices, VertexConsumer vertexConsumer,
                                     double x, double y, double z,
                                     OutlineRenderState state, int color, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;
        
        BlockPos pos = state.pos();
        BlockState blockState = client.world.getBlockState(pos);

        // Алтарь может быть заново активирован сервером после восстановления,
        // пока клиентская карта мультиблоков ещё не обновилась. Для него
        // достаточно проверить фактическую конструкцию в клиентском мире.
        BlockPos altarOrigin = EventAltarHandler.findValidAltarOrigin(client.world, pos);
        if (altarOrigin != null) {
            if (altarOrigin.equals(lastMultiblockOrigin)) {
                ci.cancel();
                return;
            }

            lastMultiblockOrigin = altarOrigin;
            VoxelShape altarShape = VoxelShapes.cuboid(-1, -2, -1, 2, 3, 2);
            VertexRendering.drawOutline(matrices, vertexConsumer, altarShape,
                (double) altarOrigin.getX() - x,
                (double) altarOrigin.getY() - y,
                (double) altarOrigin.getZ() - z,
                color);
            ci.cancel();
            return;
        }
        
        // Проверка через MultiblockManager
        MultiblockManager manager = MultiblockManager.getInstance();
        if (manager.isPartOfStructure(pos) && manager.matchesRegisteredBlock(pos, blockState)) {
            BlockPos originPos = manager.getOriginPos(pos);
            
            // Если уже рисовали outline для этой структуры в этом кадре, пропускаем
            if (originPos != null && originPos.equals(lastMultiblockOrigin)) {
                ci.cancel();
                return;
            }
            
            lastMultiblockOrigin = originPos;
            VoxelShape shape = manager.getOutlineShape(pos);
            
            if (shape != null && originPos != null) {
                // Рисуем outline относительно origin позиции
                VertexRendering.drawOutline(matrices, vertexConsumer, shape,
                    (double)originPos.getX() - x, 
                    (double)originPos.getY() - y, 
                    (double)originPos.getZ() - z, 
                    color);
                ci.cancel();
            }
        }
        // Проверка через интерфейс IMultiblock (для блоков, которые сами управляют структурой)
        else if (blockState.getBlock() instanceof IMultiblock multiblock) {
            BlockPos originPos = multiblock.getOriginPos(client.world, pos, blockState);
            
            if (originPos != null) {
                // Если уже рисовали outline для этой структуры в этом кадре, пропускаем
                if (originPos.equals(lastMultiblockOrigin)) {
                    ci.cancel();
                    return;
                }
                
                lastMultiblockOrigin = originPos;
                VoxelShape shape = multiblock.getFullOutlineShape(client.world, originPos, blockState);
                
                // Рисуем outline относительно origin позиции
                VertexRendering.drawOutline(matrices, vertexConsumer, shape,
                    (double)originPos.getX() - x, 
                    (double)originPos.getY() - y, 
                    (double)originPos.getZ() - z, 
                    color);
                ci.cancel();
            }
        }
    }

    /**
     * Сбрасывает флаг мультиблока в начале каждого кадра.
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void onRenderStart(CallbackInfo ci) {
        lastMultiblockOrigin = null;
    }
}
