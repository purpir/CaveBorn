package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.model.BasicItemModel;
import net.minecraft.client.render.item.model.SpecialItemModel;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.purpir.client.render.SolarGlint;
import ru.purpir.component.ModComponents;

@Mixin({BasicItemModel.class, SpecialItemModel.class})
abstract class SolarItemModelMixin {
    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/item/ItemRenderState;newLayer()Lnet/minecraft/client/render/item/ItemRenderState$LayerRenderState;"))
    private ItemRenderState.LayerRenderState caveborn$markSolarLayer(ItemRenderState.LayerRenderState layer,
                                                                     ItemRenderState state, ItemStack stack) {
        if (stack.getOrDefault(ModComponents.SOLAR_INFUSED, false)) {
            layer.setData(SolarGlint.INFUSED, true);
            // The GUI caches models by key, including otherwise identical enchanted items.
            state.addModelKey(SolarGlint.INFUSED);
        }
        return layer;
    }
}
