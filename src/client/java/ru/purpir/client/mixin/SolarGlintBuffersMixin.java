package ru.purpir.client.mixin;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.client.render.BufferBuilderStorage;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.BufferAllocator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.client.render.SolarGlint;

@Mixin(BufferBuilderStorage.class)
abstract class SolarGlintBuffersMixin {
    // Keep each glint after its base geometry, even when several items share a buffer.
    @Inject(method = "assignBufferBuilder", at = @At("TAIL"))
    private static void caveborn$addGlintBuffer(Object2ObjectLinkedOpenHashMap<RenderLayer, BufferAllocator> buffers,
                                                RenderLayer layer, CallbackInfo ci) {
        RenderLayer solar = SolarGlint.forLayer(layer);
        if (solar != null) buffers.put(solar, new BufferAllocator(solar.getExpectedBufferSize()));
    }
}
