package ru.purpir.client.mixin;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.item.ItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.purpir.client.render.SolarGlint;
import ru.purpir.client.render.SolarGlintQueue;

@Mixin(ItemRenderState.LayerRenderState.class)
abstract class SolarItemLayerMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
    private OrderedRenderCommandQueue caveborn$solarQueue(OrderedRenderCommandQueue queue) {
        var layer = (ItemRenderState.LayerRenderState) (Object) this;
        if (queue instanceof OrderedRenderCommandQueueImpl target && Boolean.TRUE.equals(layer.getData(SolarGlint.INFUSED))) {
            return new SolarGlintQueue(target);
        }
        return queue;
    }
}
