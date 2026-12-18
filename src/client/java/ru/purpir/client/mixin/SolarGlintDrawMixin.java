package ru.purpir.client.mixin;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.client.render.SolarGlint;

@Mixin(VertexConsumerProvider.Immediate.class)
abstract class SolarGlintDrawMixin {
    // World rendering explicitly flushes the vanilla glint layers before translucency.
    @Inject(method = "draw(Lnet/minecraft/client/render/RenderLayer;)V", at = @At("TAIL"))
    private void caveborn$drawSolarGlint(RenderLayer layer, CallbackInfo ci) {
        RenderLayer solar = SolarGlint.forLayer(layer);
        if (solar != null) ((VertexConsumerProvider.Immediate) (Object) this).draw(solar);
    }
}
